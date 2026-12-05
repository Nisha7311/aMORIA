package com.twoverse.app.call

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock
import com.twoverse.app.data.sync.ContentRemote
import com.twoverse.app.data.sync.Signal
import com.twoverse.app.domain.Calls
import com.twoverse.app.domain.Candidates
import com.twoverse.app.domain.Ice
import com.twoverse.app.domain.newId
import com.twoverse.app.domain.patchOf
import com.twoverse.app.notify.Notifier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoSource
import org.webrtc.VideoTrack

enum class Phase { IDLE, CALLING, RINGING, CONNECTING, CONNECTED }

data class CallState(
    val phase: Phase = Phase.IDLE,
    val video: Boolean = false,
    val muted: Boolean = false,
    val cameraOff: Boolean = false,
    val speaker: Boolean = false,
    val frontCamera: Boolean = true,
    /** The partner's phone has confirmed it is ringing. */
    val partnerRinging: Boolean = false,
    val reconnecting: Boolean = false,
    /** [SystemClock.elapsedRealtime] when media first connected; 0 before that. */
    val connectedAt: Long = 0,
    val local: VideoTrack? = null,
    val remote: VideoTrack? = null,
    val note: String? = null,
)

/** What one phone knows about a call, for the shared history. An empty outcome means it is starting. */
data class CallLog(
    val id: String,
    val outgoing: Boolean,
    val video: Boolean,
    val startedAt: Long,
    val outcome: String = "",
    val seconds: Long = 0,
)

/**
 * One-to-one WebRTC calls. Offers and answers travel through the backend with all
 * network candidates included; audio and video flow directly between the phones
 * (or through a TURN relay when one is configured).
 */
class CallManager(
    private val context: Context,
    private val remote: ContentRemote,
    private val scope: CoroutineScope,
    private val relay: () -> Relay,
    private val record: (CallLog) -> Unit,
    private val isFinished: (callId: String) -> Boolean,
    private val log: (String) -> Unit = {},
) {
    private val _state = MutableStateFlow(CallState())
    val state = _state.asStateFlow()

    val egl: EglBase by lazy { EglBase.create() }
    private val factory: PeerConnectionFactory by lazy {
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(context).createInitializationOptions(),
        )
        PeerConnectionFactory.builder()
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(egl.eglBaseContext, true, true))
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(egl.eglBaseContext))
            .createPeerConnectionFactory()
    }

    private var connection: PeerConnection? = null
    private var audio: AudioTrack? = null
    private var audioSource: AudioSource? = null
    private var capturer: CameraVideoCapturer? = null
    private var videoSource: VideoSource? = null
    private var textureHelper: SurfaceTextureHelper? = null
    private var gathered = CompletableDeferred<Unit>()
    private var mine = Candidates()
    private var theirs = Candidates()
    private var current = CallLog("", outgoing = false, video = false, startedAt = 0)
    private var offer = ""
    private var lastSignal = 0L
    private var watcher: Job? = null
    private val signalLock = Mutex()

    /** Reads new signals; called on server changes and while a call is active. */
    suspend fun poll() = signalLock.withLock {
        try {
            withContext(NonCancellable) {
              remote.signals(lastSignal).forEach {
                lastSignal = maxOf(lastSignal, it.id)
                log("received ${it.type} (${it.age}s old)")
                handle(it)
              }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Retried on the next change or tick.
        }
    }

    private fun Signal.string(key: String) = (payload[key] as? JsonPrimitive)?.contentOrNull

    private suspend fun handle(signal: Signal) {
        val mine = signal.callId == current.id && _state.value.phase != Phase.IDLE
        when (signal.type) {
            "offer" -> {
                if (signal.age > RING_SECONDS || isFinished(signal.callId)) return
                if (_state.value.phase == Phase.CALLING && current.outgoing) {
                    // Both called at once: both phones keep the call with the smaller id.
                    if (signal.callId > current.id) return
                    finish(null, Calls.MERGED)
                }
                if (_state.value.phase != Phase.IDLE) {
                    if (signal.callId != current.id) send(signal.callId, "busy")
                    return
                }
                offer = signal.string("sdp") ?: return
                theirs = Ice.count(offer)
                log("incoming call; caller offers $theirs")
                val video = (signal.payload["video"] as? JsonPrimitive)?.booleanOrNull ?: false
                current = CallLog(signal.callId, false, video, System.currentTimeMillis() - signal.age * 1000L)
                _state.value = CallState(Phase.RINGING, video = video, speaker = video)
                record(current)
                send(current.id, "ringing")
                watch(RING_SECONDS - signal.age)
            }
            "ringing" -> if (mine && _state.value.phase == Phase.CALLING) {
                _state.update { it.copy(partnerRinging = true) }
            }
            "answer" -> if (mine && _state.value.phase == Phase.CALLING) {
                val sdp = signal.string("sdp") ?: return
                theirs = Ice.count(sdp)
                log("answered; partner offers $theirs")
                _state.update { it.copy(phase = Phase.CONNECTING) }
                guard(current.id) { set(connection ?: error("closed"), SessionDescription(SessionDescription.Type.ANSWER, sdp), local = false) }
                watch(CONNECT_SECONDS)
            }
            "decline" -> if (mine) finish("Call declined.", Calls.DECLINED)
            "busy" -> if (mine) finish("Your partner is on another call.", Calls.BUSY)
            "end" -> if (mine) {
                finish("Call ended.", if (_state.value.phase == Phase.CONNECTING) Calls.FAILED else Calls.MISSED)
            }
        }
    }

    /** Microphone (and camera) permission must already be granted. */
    fun start(video: Boolean) {
        if (_state.value.phase != Phase.IDLE) return
        current = CallLog(newId(), true, video, System.currentTimeMillis())
        mine = Candidates()
        theirs = Candidates()
        log("calling (${if (video) "video" else "voice"})")
        _state.value = CallState(Phase.CALLING, video = video, speaker = video)
        record(current)
        val id = current.id
        scope.launch {
            guard(id) {
                val peer = prepare(video)
                val sdp = describe(peer, offering = true)
                // The caller may have hung up while the connection was being prepared.
                if (current.id != id || _state.value.phase != Phase.CALLING) return@guard
                remote.sendSignal(id, "offer", patchOf("sdp" to sdp, "video" to video))
                log("offer sent: $mine")
                watch(RING_SECONDS)
            }
        }
    }

    fun accept() {
        if (_state.value.phase != Phase.RINGING) return
        Notifier.cancelCall(context)
        log("accepted")
        _state.update { it.copy(phase = Phase.CONNECTING) }
        val id = current.id
        scope.launch {
            guard(id) {
                val peer = prepare(_state.value.video)
                set(peer, SessionDescription(SessionDescription.Type.OFFER, offer), local = false)
                val sdp = describe(peer, offering = false)
                if (current.id != id || _state.value.phase == Phase.IDLE) return@guard
                remote.sendSignal(id, "answer", patchOf("sdp" to sdp))
                log("answer sent: $mine")
                watch(CONNECT_SECONDS)
            }
        }
    }

    fun hangUp() {
        val phase = _state.value.phase
        if (phase == Phase.IDLE) return
        val id = current.id
        val declining = phase == Phase.RINGING
        finish(
            null,
            when (phase) {
                Phase.RINGING -> Calls.DECLINED
                Phase.CONNECTING -> Calls.FAILED
                else -> Calls.MISSED
            },
        )
        scope.launch { send(id, if (declining) "decline" else "end") }
    }

    fun clearNote() = _state.update { it.copy(note = null) }

    fun toggleMute() {
        val muted = !_state.value.muted
        audio?.setEnabled(!muted)
        _state.update { it.copy(muted = muted) }
    }

    fun toggleCamera() {
        val off = !_state.value.cameraOff
        _state.value.local?.setEnabled(!off)
        _state.update { it.copy(cameraOff = off) }
    }

    fun switchCamera() {
        capturer?.switchCamera(object : CameraVideoCapturer.CameraSwitchHandler {
            override fun onCameraSwitchDone(front: Boolean) {
                _state.update { it.copy(frontCamera = front) }
            }

            override fun onCameraSwitchError(error: String?) = Unit
        })
    }

    fun toggleSpeaker() {
        val speaker = !_state.value.speaker
        route(speaker)
        _state.update { it.copy(speaker = speaker) }
    }

    @Suppress("DEPRECATION")
    private fun route(speaker: Boolean) {
        val manager = context.getSystemService(AudioManager::class.java)
        if (Build.VERSION.SDK_INT >= 31) {
            val builtIn = manager.availableCommunicationDevices
                .firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
            if (speaker && builtIn != null) manager.setCommunicationDevice(builtIn) else manager.clearCommunicationDevice()
        } else {
            manager.isSpeakerphoneOn = speaker
        }
    }

    /** Polls while a call is active, and gives up if it does not progress in time. */
    private fun watch(limitSeconds: Int) {
        watcher?.cancel()
        val id = current.id
        watcher = scope.launch {
            var waited = 0
            while (current.id == id && _state.value.phase != Phase.IDLE) {
                delay(TICK)
                waited += TICK.toInt()
                poll()
                val phase = _state.value.phase
                if (current.id != id || phase == Phase.IDLE || _state.value.connectedAt != 0L) continue
                if (waited > limitSeconds * 1000) {
                    if (phase == Phase.CONNECTING) {
                        finish(Ice.failure(mine, theirs), Calls.FAILED)
                    } else {
                        finish(if (phase == Phase.RINGING) "Missed call." else "No answer.", Calls.MISSED)
                    }
                    send(id, "end")
                }
            }
        }
    }

    private suspend fun send(id: String, type: String) {
        runCatching { remote.sendSignal(id, type, patchOf()) }
    }

    /** [id] keeps a late failure of an old call from ending a newer one. */
    private suspend fun guard(id: String, block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log("error: ${e.javaClass.simpleName} ${e.message.orEmpty().take(80)}")
            if (current.id != id) return
            finish("The call could not start. Check your connection and permissions.", Calls.FAILED)
            send(id, "end")
        }
    }

    private fun prepare(video: Boolean): PeerConnection {
        gathered = CompletableDeferred()
        val peer = factory.createPeerConnection(configuration(), Observer(current.id, gathered)) ?: error("no peer connection")
        connection = peer
        context.getSystemService(AudioManager::class.java).mode = AudioManager.MODE_IN_COMMUNICATION
        route(_state.value.speaker)
        val microphone = factory.createAudioSource(MediaConstraints())
        audioSource = microphone
        audio = factory.createAudioTrack("audio", microphone)
        audio?.setEnabled(!_state.value.muted)
        peer.addTrack(audio, listOf("twoverse"))
        if (video) {
            val cameras = Camera2Enumerator(context)
            val name = cameras.deviceNames.firstOrNull(cameras::isFrontFacing) ?: cameras.deviceNames.first()
            val camera = cameras.createCapturer(name, null)
            val helper = SurfaceTextureHelper.create("camera", egl.eglBaseContext)
            val source = factory.createVideoSource(false)
            camera.initialize(helper, context, source.capturerObserver)
            camera.startCapture(640, 480, 24)
            val track = factory.createVideoTrack("video", source)
            peer.addTrack(track, listOf("twoverse"))
            capturer = camera
            textureHelper = helper
            videoSource = source
            _state.update { it.copy(local = track, frontCamera = cameras.isFrontFacing(name)) }
        }
        return peer
    }

    private suspend fun describe(peer: PeerConnection, offering: Boolean): String {
        val created = CompletableDeferred<SessionDescription>()
        val callback = object : SimpleSdp() {
            override fun onCreateSuccess(description: SessionDescription) {
                created.complete(description)
            }

            override fun onCreateFailure(error: String?) {
                created.completeExceptionally(IllegalStateException("sdp"))
            }
        }
        if (offering) peer.createOffer(callback, MediaConstraints()) else peer.createAnswer(callback, MediaConstraints())
        set(peer, created.await(), local = true)
        withTimeoutOrNull(GATHER_MILLIS) { gathered.await() }
        check(peer === connection) { "call ended" }
        return peer.localDescription.description.also { mine = Ice.count(it) }
    }

    private suspend fun set(peer: PeerConnection, description: SessionDescription, local: Boolean) {
        val done = CompletableDeferred<Unit>()
        val callback = object : SimpleSdp() {
            override fun onSetSuccess() {
                done.complete(Unit)
            }

            override fun onSetFailure(error: String?) {
                done.completeExceptionally(IllegalStateException("sdp"))
            }
        }
        if (local) peer.setLocalDescription(callback, description) else peer.setRemoteDescription(callback, description)
        done.await()
    }

    @Suppress("DEPRECATION")
    private fun finish(note: String?, outcome: String) {
        Notifier.cancelCall(context)
        val last = _state.value
        if (last.phase == Phase.IDLE) return
        val talked = last.connectedAt != 0L
        log("ended: ${if (talked) Calls.ANSWERED else outcome}${note?.let { " - $it" }.orEmpty()}")
        record(
            current.copy(
                outcome = if (talked) Calls.ANSWERED else outcome,
                seconds = if (talked) (SystemClock.elapsedRealtime() - last.connectedAt) / 1000 else 0,
            ),
        )
        val oldConnection = connection
        val oldAudio = audio
        val oldVideo = last.local
        val oldCapturer = capturer
        val oldSource = videoSource
        val oldMicrophone = audioSource
        val oldHelper = textureHelper
        connection = null
        capturer = null
        videoSource = null
        audioSource = null
        textureHelper = null
        audio = null
        _state.value = CallState(note = note)
        // WebRTC objects are released off its own callback threads.
        scope.launch {
            runCatching { oldCapturer?.stopCapture() }
            oldCapturer?.dispose()
            oldConnection?.dispose()
            // Usually released with the connection; this covers a track that never joined it.
            runCatching { oldAudio?.dispose() }
            runCatching { oldVideo?.dispose() }
            oldSource?.dispose()
            oldMicrophone?.dispose()
            oldHelper?.dispose()
        }
        route(false)
        context.getSystemService(AudioManager::class.java).mode = AudioManager.MODE_NORMAL
    }

    private fun connectionChanged(id: String, newState: PeerConnection.PeerConnectionState) {
        if (current.id != id || _state.value.phase == Phase.IDLE) return
        log("connection ${newState.name.lowercase()}")
        when (newState) {
            PeerConnection.PeerConnectionState.CONNECTED -> _state.update {
                it.copy(
                    phase = Phase.CONNECTED,
                    reconnecting = false,
                    connectedAt = if (it.connectedAt == 0L) SystemClock.elapsedRealtime() else it.connectedAt,
                )
            }
            PeerConnection.PeerConnectionState.DISCONNECTED -> {
                _state.update { it.copy(reconnecting = true) }
                scope.launch {
                    delay(RECONNECT_MILLIS)
                    if (current.id == id && _state.value.reconnecting) {
                        finish("Connection lost.", Calls.FAILED)
                        send(id, "end")
                    }
                }
            }
            PeerConnection.PeerConnectionState.FAILED -> {
                finish(if (_state.value.connectedAt == 0L) Ice.failure(mine, theirs) else "Connection lost.", Calls.FAILED)
                scope.launch { send(id, "end") }
            }
            else -> Unit
        }
    }

    private inner class Observer(private val id: String, private val done: CompletableDeferred<Unit>) : PeerConnection.Observer {
        override fun onConnectionChange(newState: PeerConnection.PeerConnectionState) {
            scope.launch { connectionChanged(id, newState) }
        }

        override fun onTrack(transceiver: RtpTransceiver) {
            val track = transceiver.receiver.track()
            if (track is VideoTrack && current.id == id) _state.update { it.copy(remote = track) }
        }

        override fun onIceGatheringChange(state: PeerConnection.IceGatheringState) {
            if (state == PeerConnection.IceGatheringState.COMPLETE) done.complete(Unit)
        }

        override fun onSignalingChange(state: PeerConnection.SignalingState) = Unit
        override fun onIceConnectionChange(state: PeerConnection.IceConnectionState) = Unit
        override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
        override fun onIceCandidate(candidate: IceCandidate) = Unit
        override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>) = Unit
        override fun onAddStream(stream: MediaStream) = Unit
        override fun onRemoveStream(stream: MediaStream) = Unit
        override fun onDataChannel(channel: DataChannel) = Unit
        override fun onRenegotiationNeeded() = Unit
    }

    private fun configuration(): PeerConnection.RTCConfiguration {
        val servers = mutableListOf(
            PeerConnection.IceServer.builder(listOf("stun:stun.l.google.com:19302", "stun:stun1.l.google.com:19302"))
                .createIceServer(),
        )
        val turn = relay()
        if (turn.urls.isNotEmpty()) {
            servers += PeerConnection.IceServer.builder(turn.urls).setUsername(turn.user).setPassword(turn.password)
                .createIceServer()
        }
        return PeerConnection.RTCConfiguration(servers).apply { sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN }
    }

    /** Asks the real servers which routes this network allows, without calling anyone. */
    suspend fun testConnection(): String {
        if (_state.value.phase != Phase.IDLE) return "Finish the current call first."
        var peer: PeerConnection? = null
        return try {
            val finished = CompletableDeferred<Unit>()
            val probe = factory.createPeerConnection(configuration(), Observer("test", finished)) ?: error("no peer connection")
            peer = probe
            val channel = probe.createDataChannel("test", DataChannel.Init())
            val created = CompletableDeferred<SessionDescription>()
            probe.createOffer(object : SimpleSdp() {
                override fun onCreateSuccess(description: SessionDescription) { created.complete(description) }
                override fun onCreateFailure(error: String?) { created.completeExceptionally(IllegalStateException("sdp")) }
            }, MediaConstraints())
            set(probe, created.await(), local = true)
            withTimeoutOrNull(TEST_MILLIS) { finished.await() }
            val found = Ice.count(probe.localDescription.description)
            channel.dispose()
            val result = "${Ice.verdict(found, relay().urls.isNotEmpty())}\n($found)"
            log("connection check: $found")
            result
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            log("connection check failed: ${e.javaClass.simpleName} ${e.message.orEmpty().take(80)}")
            "❌ The calling engine could not start on this phone: ${e.javaClass.simpleName}"
        } finally {
            peer?.dispose()
        }
    }

    private open class SimpleSdp : SdpObserver {
        override fun onCreateSuccess(description: SessionDescription) = Unit
        override fun onSetSuccess() = Unit
        override fun onCreateFailure(error: String?) = Unit
        override fun onSetFailure(error: String?) = Unit
    }

    private companion object {
        const val RING_SECONDS = 45
        const val CONNECT_SECONDS = 40
        const val GATHER_MILLIS = 8_000L
        const val TEST_MILLIS = 12_000L
        const val RECONNECT_MILLIS = 20_000L
        const val TICK = 1500L
    }
}
