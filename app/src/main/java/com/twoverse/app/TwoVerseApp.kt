package com.twoverse.app

import android.app.Application
import android.os.Build
import android.util.Log
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.decode.VideoFrameDecoder
import com.twoverse.app.call.CallLog
import com.twoverse.app.call.CallManager
import com.twoverse.app.call.CallReport
import com.twoverse.app.call.Phase
import com.twoverse.app.call.Relay
import com.twoverse.app.domain.GameLink
import com.twoverse.app.domain.Ice
import com.twoverse.app.domain.Calls
import com.twoverse.app.domain.file
import com.twoverse.app.domain.flag
import com.twoverse.app.domain.live
import com.twoverse.app.domain.text
import com.twoverse.app.domain.Chat
import com.twoverse.app.domain.long
import com.twoverse.app.domain.patchOf
import com.twoverse.app.domain.stableId
import com.twoverse.app.data.LocalDatabase
import com.twoverse.app.data.RoomItemStore
import com.twoverse.app.data.RoomSnapshotCache
import com.twoverse.app.data.SessionState
import com.twoverse.app.data.Snapshot
import com.twoverse.app.data.SnapshotCache
import com.twoverse.app.data.SupabaseBackend
import com.twoverse.app.data.sync.SyncEngine
import com.twoverse.app.domain.Money
import com.twoverse.app.domain.Styles
import com.twoverse.app.domain.Target
import com.twoverse.app.domain.Write
import com.twoverse.app.notify.ReminderNotifications
import com.twoverse.app.notify.Alarms
import com.twoverse.app.notify.Notifier
import com.twoverse.app.notify.Push
import com.twoverse.app.notify.Settings
import com.twoverse.app.notify.RoutineGuardWorker
import com.twoverse.app.notify.RoutineScheduler
import com.twoverse.app.notify.RoutineStore
import com.twoverse.app.notify.SyncWorker
import com.twoverse.app.data.AppearanceController
import com.twoverse.app.data.AppearancePreferences
import com.twoverse.app.data.SoundController
import com.twoverse.app.data.SoundPreferences
import com.twoverse.app.domain.SoundCategory
import com.twoverse.app.notify.Ringer
import com.twoverse.app.notify.SoundChannels
import com.twoverse.app.notify.SoundLibrary
import com.twoverse.app.notify.SoundPlayer
import com.twoverse.app.notify.Visibility
import com.twoverse.app.notify.ring
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import com.twoverse.app.ui.Look
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.time.YearMonth

open class TwoVerseApp : Application(), ImageLoaderFactory {
    /** Animated GIFs and video thumbnails. */
    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .components {
            add(if (Build.VERSION.SDK_INT >= 28) ImageDecoderDecoder.Factory() else GifDecoder.Factory())
            add(VideoFrameDecoder.Factory())
        }
        .build()

    val isConfigured: Boolean
        get() = BuildConfig.SUPABASE_URL.startsWith("https://") && BuildConfig.SUPABASE_ANON_KEY.isNotBlank()

    val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main.immediate +
            CoroutineExceptionHandler { _, error -> Log.e("TwoVerse", "background task failed: ${error.javaClass.simpleName}") },
    )
    val backend: SupabaseBackend by lazy { SupabaseBackend(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_ANON_KEY) }
    private val database by lazy { LocalDatabase.open(this) }
    val cache: SnapshotCache by lazy { RoomSnapshotCache(database) }
    val engine by lazy { SyncEngine(RoomItemStore(database), backend, File(filesDir, "media")) }
    val settings by lazy { Settings(this) }
    val routines by lazy { RoutineStore(this) }
    val appearance by lazy { AppearanceController(AppearancePreferences(this)) { if (isConfigured) backend else null } }
    val callReport by lazy { CallReport(this) }
    val visibility = Visibility()
    val soundLibrary by lazy { SoundLibrary(this) }
    val channels by lazy { SoundChannels(this, soundLibrary) }
    val sounds by lazy {
        SoundController(SoundPreferences(this), appearance.lastAccount, { if (isConfigured) backend else null }) { channels.apply(it) }
    }
    /** Previews in the sound settings. */
    val preview by lazy { SoundPlayer(this) }
    private val ringer by lazy { Ringer(this) }

    /** Settings typed on this phone win over any relay built into the app. */
    fun relay(): Relay =
        if (Ice.relayUrls(settings.relayUrls).isNotEmpty()) {
            Relay(Ice.relayUrls(settings.relayUrls), settings.relayUser, settings.relayPassword)
        } else {
            Relay(Ice.relayUrls(BuildConfig.TURN_URL), BuildConfig.TURN_USERNAME, BuildConfig.TURN_PASSWORD)
        }

    val calls by lazy {
        CallManager(
            this, backend, scope,
            relay = ::relay,
            log = callReport::add,
            record = ::recordCall,
            isFinished = { id -> engine.state.value.items.any { it.id == id && it.text("outcome").isNotEmpty() } },
        )
    }

    private fun processName(): String? =
        if (Build.VERSION.SDK_INT >= 28) getProcessName()
        else runCatching { File("/proc/self/cmdline").readText().trim('\u0000', ' ', '\n') }.getOrNull()

    override fun onCreate() {
        super.onCreate()
        // The game has its own process and starts none of Amoria's services there.
        if (GameLink.isGameProcess(processName())) return
        Look.assets = assets
        Look.bind(appearance.prefs.value, filesDir)
        registerActivityLifecycleCallbacks(visibility)
        startServices()
    }

    protected open fun startServices() {
        Notifier.createChannels(this)
        if (isConfigured) {
            Push.start(this)
            SyncWorker.schedule(this)
            watchCalls()
            // Reminder alarms are rebuilt on every start and re-checked every half hour.
            RoutineGuardWorker.schedule(this)
            RoutineScheduler.refresh(this, catchUp = true)
        }
        scope.launch { visibility.visible.collect { if (!it) preview.stop() } }
    }

    /** Looks for a call at once, rather than at the next regular check. */
    fun checkCalls() {
        if (isConfigured) scope.launch { calls.poll() }
    }

    /**
     * The one place that decides what rings: the chosen ringtone inside Amoria while it
     * is in front, otherwise the call notification. Never both.
     */
    private fun watchCalls() {
        scope.launch {
            var rang = false
            combine(calls.state.map { it.phase to it.video }.distinctUntilChanged(), visibility.visible) { call, front -> call to front }
                .collect { (call, visible) ->
                    val (phase, video) = call
                    val category = if (video) SoundCategory.VIDEO_CALL else SoundCategory.VOICE_CALL
                    if (phase == Phase.RINGING) {
                        preview.stop()
                        if (visible) {
                            Notifier.cancelCall(this@TwoVerseApp)
                            ringer.ring(soundLibrary, category, sounds.prefs.value.choice(category), sounds.prefs.value.ringVolume)
                        } else {
                            ringer.stop()
                            val partner = if (engine.state.value.slot == 1) 2 else 1
                            Notifier.ringing(this@TwoVerseApp, category, nameOf(partner), if (video) "Incoming video call" else "Incoming voice call")
                        }
                        rang = true
                    } else {
                        ringer.stop()
                        // Only after ringing here: a notification posted by push must survive start-up.
                        if (rang) Notifier.cancelCall(this@TwoVerseApp)
                        rang = false
                    }
                }
        }
    }

    /** The signed-in account's accent, for system notifications. */
    fun accentColour(): Int = Styles.resolve(appearance.prefs.value).accent.toInt()

    private var names: Map<Int, String> = emptyMap()

    /** The shared name (nickname if set) of the partner in [slot]. */
    fun nameOf(slot: Int): String = names[slot] ?: "Amoria"

    suspend fun openSpace(snapshot: Snapshot) {
        names = snapshot.members.associate { it.slot to it.displayName }
        val couple = snapshot.couple ?: return
        val me = snapshot.me ?: return
        engine.open(snapshot.userId, couple.id, me.slot)
    }

    /** Sync, then raise anything the user should hear about. */
    suspend fun syncAndNotify(): Boolean {
        var ok = engine.sync()
        if (ok && acknowledgeDelivery()) ok = engine.sync()
        if (ok) {
            try {
                backend.notices(settings.lastNotice).forEach {
                    val action = Target.parse(it.target)
                    if (action != null) ReminderNotifications.deliver(this, action, it.title, it.body)
                    else Notifier.show(this, "notice:${it.id}", it.type, it.title, it.body, it.target)
                    settings.lastNotice = maxOf(settings.lastNotice, it.id)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Notices are fetched again next time.
            }
        }
        warnBudgets()
        announceMissedCalls()
        keepPortraits()
        Alarms.refresh(this)
        watchRoutines()
        return ok
    }

    private var routineSignature = ""

    /** A shared routine that arrived, changed or was deleted needs its alarm set, moved or cancelled. */
    private fun watchRoutines() {
        val signature = engine.state.value.items.filter { it.kind == "routine" }
            .joinToString("|") { "${it.id}:${it.deleted}:${it.data.hashCode()}" }
        if (signature != routineSignature) {
            routineSignature = signature
            RoutineScheduler.refresh(this)
        }
    }

    /** Tells the partner their messages reached this phone. */
    private suspend fun acknowledgeDelivery(): Boolean {
        val state = engine.state.value
        if (!state.loaded) return false
        val latest = Chat.latestFrom(state.items, state.slot)
        val mine = Chat.receipt(state.items, state.coupleId, state.slot)
        if (latest <= (mine?.long("delivered") ?: 0)) return false
        engine.write("receipt", stableId("receipt", state.coupleId, state.slot), patchOf("delivered" to latest))
        return true
    }

    /** Writes this phone's view of a call into the shared history. */
    private fun recordCall(log: CallLog) {
        scope.launch {
            val state = engine.state.value
            if (!state.loaded) return@launch
            val existing = state.items.firstOrNull { it.id == log.id }
            if (!Calls.mayRecord(existing, log.outcome)) return@launch
            val partner = if (state.slot == 1) 2 else 1
            val fields = mutableListOf<Pair<String, Any?>>(
                "from" to if (log.outgoing) state.slot else partner, "video" to log.video, "at" to log.startedAt,
            )
            if (log.outcome.isNotEmpty()) fields += listOf("outcome" to log.outcome, "seconds" to log.seconds)
            engine.write("call", log.id, patchOf(*fields.toTypedArray()))
            syncAndNotify()
        }
    }

    private fun announceMissedCalls() {
        val state = engine.state.value
        val recent = System.currentTimeMillis() - 24 * 60 * 60 * 1000
        Calls.history(state.items).filter { Calls.isMissed(it, state.slot) && it.long("at") > recent }.forEach {
            Notifier.show(
                this, "missed:${it.id}", "missed", "Missed call 💔",
                if (it.flag("video")) "You missed a video call" else "You missed a voice call", "chat",
            )
        }
    }

    /** Keeps both profile pictures on the phone, so the call screen can show them at once. */
    private suspend fun keepPortraits() {
        engine.state.value.items.live("sticker").filter { it.data.containsKey("avatarOf") }
            .forEach { item -> item.file()?.let { engine.fetch(it.id) } }
    }

    private fun warnBudgets() {
        val month = YearMonth.now()
        Money.budgets(engine.state.value.items, month).filter { it.over || it.near }.forEach {
            Notifier.show(
                this, "budget:${it.item.id}:$month:${it.over}", "expense",
                if (it.over) "Budget exceeded" else "Budget almost used",
                "${it.category}: ${Money.format(it.spent, settings.currency)} of ${Money.format(it.limit, settings.currency)}",
                "money",
            )
        }
    }

    suspend fun backgroundSync(): Boolean {
        if (!isConfigured) return true
        val session = withTimeoutOrNull(15_000) { backend.session.first { it != SessionState.LOADING } }
        if (session != SessionState.SIGNED_IN) return session == SessionState.SIGNED_OUT
        val userId = backend.currentUserId() ?: return false
        openSpace(cache.load(userId)?.takeIf { it.isPaired } ?: return true)
        calls.poll()
        val ok = syncAndNotify()
        return ok
    }

    /** Opens the signed-in account's saved data without needing the network. */
    suspend fun openCachedSpace(): Boolean {
        if (!isConfigured) return false
        val account = appearance.lastAccount
        // A deliberate sign-out deletes this copy, so nothing can act afterwards.
        val snapshot = (if (account.isEmpty()) cache.latest() else cache.load(account))?.takeIf { it.isPaired } ?: return false
        openSpace(snapshot)
        return engine.state.value.loaded
    }

    /** Saves changes on this phone at once and queues them for the server. */
    suspend fun apply(writes: List<Write>) {
        if (writes.isEmpty()) return
        writes.forEach { engine.write(it.kind, it.id, it.patch, it.deleted) }
        Alarms.refresh(this)
        SyncWorker.soon(this)
    }

    fun registerPush(token: String) {
        if (!isConfigured) return
        scope.launch { runCatching { backend.registerDevice(token) } }
    }

    /** Called only for a deliberate sign-out, while the session is still valid. */
    suspend fun forgetAccount() {
        // Done before signing out, so this phone stops receiving the account's pushes.
        Push.currentToken()?.let { runCatching { backend.unregisterDevice(it) } }
        Alarms.schedule(this, emptyList())
        RoutineScheduler.cancelAll(this)
        engine.wipe()
        File(cacheDir, "shared").deleteRecursively()
        settings.forgetAccount()
    }
}
