package com.twoverse.app.ui

import android.app.Activity
import android.media.AudioManager
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.twoverse.app.R
import com.twoverse.app.call.CallManager
import com.twoverse.app.call.CallState
import com.twoverse.app.call.Phase
import com.twoverse.app.data.sync.Item
import com.twoverse.app.domain.Calls
import com.twoverse.app.domain.Colour
import com.twoverse.app.domain.flag
import com.twoverse.app.domain.long
import com.twoverse.app.domain.text
import com.twoverse.app.notify.Notifier
import kotlinx.coroutines.delay
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private val callClock = DateTimeFormatter.ofPattern("h:mm a")
private val shadowed = TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.8f), Offset(0f, 2f), 10f))

/** The partner's picture filling the screen, darkened where text and buttons sit. */
@Composable
private fun Portrait(space: Space) {
    val slot = space.snapshot.partner?.slot ?: 0
    val shared = avatarFile(space, slot)
    var picture by remember(shared?.id) { mutableStateOf<File?>(null) }
    LaunchedEffect(shared?.id, space.state.offline) {
        if (picture == null && shared != null) picture = runCatching { space.app.engine.fetch(shared.id) }.getOrNull()
    }
    val image = picture
    Box(Modifier.fillMaxSize()) {
        if (image != null) {
            AsyncImage(image, space.partnerName, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            FantasySky(decorated = false) {
                Art(R.drawable.art_couple, Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(300.dp).fadeTop())
                Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.size(170.dp).shadow(30.dp, CircleShape, spotColor = Pink).clip(CircleShape)
                            .background(Brush.linearGradient(listOf(ButtonColour, Pink)))
                            .border(3.dp, GoldEdge, CircleShape),
                        Alignment.Center,
                    ) { Text(space.partnerName.take(1).uppercase(), color = Color.White, fontSize = 76.sp, fontWeight = FontWeight.Bold) }
                }
            }
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to veil.copy(alpha = 0.84f), 0.3f to veil.copy(alpha = 0.22f), 0.62f to veil.copy(alpha = 0.34f), 1f to veil.copy(alpha = 0.93f),
                ),
            ),
        )
    }
}

@Composable
private fun RoundControl(icon: String, label: String, color: Color, big: Boolean = false, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(if (big) 78.dp else 62.dp)
                .shadow(14.dp, CircleShape, spotColor = color, ambientColor = color)
                .clip(CircleShape).background(color).border(1.6.dp, GoldEdge, CircleShape)
                .clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
            Alignment.Center,
        ) { Text(icon, fontSize = if (big) 32.sp else 25.sp, color = Color.White) }
        Text(label, Modifier.padding(top = 5.dp), color = Color.White, fontSize = 12.sp, style = shadowed)
    }
}

private val veil: Color get() = Color(Colour.mix(Look.style.buttonDeep, Colour.BLACK, 0.78f))
private val glassButton: Color get() = Color(Colour.mix(Look.style.button, Colour.BLACK, 0.55f)).copy(alpha = 0.75f)
private val lightMetal: Color get() = Color(Colour.mix(Look.style.metal, Colour.WHITE, 0.45f))
private val activeButton: Color get() = ButtonColour
private val endRed = Color(0xFFE5324B)
private val acceptGreen = Color(0xFF22B35E)

/** Ringtone for the person being called, a soft ring-back tone for the caller. */
@Composable
private fun CallSounds(phase: Phase) {
    val context = LocalContext.current
    DisposableEffect(phase) {
        val ringtone = if (phase == Phase.RINGING) {
            runCatching {
                RingtoneManager.getRingtone(context, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE))?.apply {
                    if (Build.VERSION.SDK_INT >= 28) isLooping = true
                    val manager = context.getSystemService(AudioManager::class.java)
                    if (manager.ringerMode == AudioManager.RINGER_MODE_NORMAL) play()
                }
            }.getOrNull()
        } else {
            null
        }
        val tone = if (phase == Phase.CALLING) {
            runCatching {
                ToneGenerator(AudioManager.STREAM_VOICE_CALL, 55).apply { startTone(ToneGenerator.TONE_SUP_RINGTONE) }
            }.getOrNull()
        } else {
            null
        }
        onDispose {
            ringtone?.stop()
            tone?.stopTone()
            tone?.release()
        }
    }
}

@Composable
fun CallScreen(space: Space, calls: CallManager, call: CallState, onAccept: () -> Unit) {
    val activity = LocalContext.current as? Activity
    DisposableEffect(Unit) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        Notifier.visibleTarget = "call"
        Notifier.cancelCall(space.app)
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            Notifier.visibleTarget = null
        }
    }
    CallSounds(call.phase)
    BackHandler {}

    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(call.connectedAt) {
        while (true) {
            now = SystemClock.elapsedRealtime()
            delay(500)
        }
    }
    val status = when {
        call.reconnecting -> "Reconnecting…"
        call.phase == Phase.RINGING -> if (call.video) "Incoming video call 💕" else "Incoming voice call 💕"
        call.phase == Phase.CALLING -> if (call.partnerRinging) "Ringing…" else "Calling…"
        call.phase == Phase.CONNECTING -> "Connecting…"
        else -> Calls.duration((now - call.connectedAt) / 1000)
    }
    val remoteVideo = call.remote.takeIf { call.video && call.phase == Phase.CONNECTED }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (remoteVideo != null) VideoSurface(calls, remoteVideo, Modifier.fillMaxSize(), onTop = false, mirror = false)
        else Portrait(space)

        val local = call.local
        if (call.video && local != null) FloatingPreview(calls, local, call)

        Column(
            Modifier.align(Alignment.TopCenter).safeDrawingPadding().padding(top = 36.dp, start = 20.dp, end = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("♕ Amoria", color = lightMetal, fontSize = 14.sp, style = shadowed)
            Text(
                space.partnerName, fontFamily = Script, fontWeight = FontWeight.Bold, fontSize = 44.sp, lineHeight = 52.sp,
                color = Color.White, textAlign = TextAlign.Center, style = shadowed,
            )
            Ornament()
            Text(status, Modifier.padding(top = 4.dp), color = Color.White, fontSize = 17.sp, style = shadowed)
        }

        Column(
            Modifier.align(Alignment.BottomCenter).safeDrawingPadding().fillMaxWidth().padding(bottom = 26.dp, start = 14.dp, end = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            if (call.phase == Phase.RINGING) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
                    RoundControl("✕", "Decline", endRed, big = true, onClick = calls::hangUp)
                    RoundControl(if (call.video) "📹" else "📞", "Accept", acceptGreen, big = true, onClick = onAccept)
                }
            } else {
                if (call.video) {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
                        RoundControl(if (call.cameraOff) "🚫" else "📹", if (call.cameraOff) "Camera off" else "Camera on", if (call.cameraOff) activeButton else glassButton, onClick = calls::toggleCamera)
                        RoundControl("🔄", "Flip", glassButton, onClick = calls::switchCamera)
                    }
                }
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
                    RoundControl(if (call.muted) "🔇" else "🎤", if (call.muted) "Muted" else "Mute", if (call.muted) activeButton else glassButton, onClick = calls::toggleMute)
                    RoundControl("📵", "End call", endRed, big = true, onClick = calls::hangUp)
                    RoundControl(if (call.speaker) "🔊" else "🔈", "Speaker", if (call.speaker) activeButton else glassButton, onClick = calls::toggleSpeaker)
                }
            }
        }
    }
}

/** The small self-view, which can be dragged anywhere on screen. */
@Composable
private fun FloatingPreview(calls: CallManager, track: VideoTrack, call: CallState) {
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
        val density = LocalDensity.current
        val width = 112.dp
        val height = 156.dp
        val maxX = with(density) { (maxWidth - width).toPx() }.coerceAtLeast(0f)
        val maxY = with(density) { (maxHeight - height).toPx() }.coerceAtLeast(0f)
        val start = with(density) { Offset(maxX - 14.dp.toPx(), 170.dp.toPx()) }
        var position by remember { mutableStateOf<Offset?>(null) }
        val at = position ?: start
        val place = Modifier.offset { IntOffset(at.x.coerceIn(0f, maxX).roundToInt(), at.y.coerceIn(0f, maxY).roundToInt()) }
            .size(width, height)
        VideoSurface(calls, track, place, onTop = true, mirror = call.frontCamera)
        // A clear layer above the video takes the drag, since the video surface cannot.
        Box(
            place.border(1.6.dp, GoldEdge, RoundedCornerShape(4.dp))
                .pointerInput(maxX, maxY) {
                    detectDragGestures { change, drag ->
                        change.consume()
                        val from = position ?: start
                        position = Offset((from.x + drag.x).coerceIn(0f, maxX), (from.y + drag.y).coerceIn(0f, maxY))
                    }
                },
            Alignment.Center,
        ) { if (call.cameraOff) Text("Camera off", color = Color.White, fontSize = 12.sp, style = shadowed) }
    }
}

@Composable
private fun VideoSurface(calls: CallManager, track: VideoTrack, modifier: Modifier, onTop: Boolean, mirror: Boolean) {
    key(track) {
        var view by remember { mutableStateOf<SurfaceViewRenderer?>(null) }
        AndroidView(
            factory = { context ->
                SurfaceViewRenderer(context).apply {
                    init(calls.egl.eglBaseContext, null)
                    setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                    setZOrderMediaOverlay(onTop)
                    runCatching { track.addSink(this) }
                    view = this
                }
            },
            update = { it.setMirror(mirror) },
            modifier = modifier,
        )
        DisposableEffect(Unit) {
            onDispose {
                view?.let {
                    // The track may already be released when the call ends.
                    runCatching { track.removeSink(it) }
                    it.release()
                }
            }
        }
    }
}

@Composable
fun CallHistory(space: Space, onCall: (video: Boolean) -> Unit) {
    var checking by rememberSaveable { mutableStateOf(false) }
    if (checking) ConnectionCheck(space) { checking = false }
    Box(Modifier.fillMaxWidth(), Alignment.Center) {
        RoyalOutlined(onClick = { checking = true }) { Text("🩺 Connection check") }
    }
    var filter by rememberSaveable { mutableStateOf("all") }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) {
        RoyalButton(onClick = { onCall(false) }) { Text("📞 Voice call") }
        RoyalButton(onClick = { onCall(true) }) { Text("📹 Video call") }
    }
    Chips(listOf("all" to "All", "in" to "Incoming", "out" to "Outgoing", "missed" to "Missed"), filter) { filter = it }
    val calls = Calls.history(space.items).filter {
        when (filter) {
            "in" -> !Calls.isOutgoing(it, space.mySlot)
            "out" -> Calls.isOutgoing(it, space.mySlot)
            "missed" -> Calls.isMissed(it, space.mySlot)
            else -> true
        }
    }
    if (calls.isEmpty()) Panel { Hint("No calls here yet.") }
    calls.take(150).forEach { CallRow(space, it) { onCall(it.flag("video")) } }
}

@Composable
private fun CallRow(space: Space, call: Item, onCallBack: () -> Unit) {
    val outgoing = Calls.isOutgoing(call, space.mySlot)
    val missed = Calls.isMissed(call, space.mySlot)
    val whenMade = Instant.ofEpochMilli(call.long("at")).atZone(ZoneId.systemDefault())
    Row(Modifier.fillMaxWidth().royalGlass(20).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Avatar(space, space.snapshot.partner?.slot ?: 0, 46.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(space.partnerName, color = if (missed) Danger else Cream, fontWeight = FontWeight.Bold)
            Text(
                (if (outgoing) "↗ " else "↙ ") + Calls.label(call, space.mySlot) + " · " + (if (call.flag("video")) "Video" else "Voice") +
                    if (call.text("outcome") == Calls.ANSWERED) " · ${Calls.duration(call.long("seconds"))}" else "",
                color = if (missed) Danger else Cream, fontSize = 12.sp,
            )
            Hint("${formatDay(whenMade.toLocalDate())} · ${whenMade.format(callClock)}")
        }
        Text(
            if (call.flag("video")) "📹" else "📞",
            Modifier.clip(CircleShape).background(glassButton).border(1.dp, GoldEdge, CircleShape)
                .clickable(role = Role.Button, onClickLabel = "Call back", onClick = onCallBack).padding(12.dp),
            fontSize = 20.sp,
        )
    }
}
