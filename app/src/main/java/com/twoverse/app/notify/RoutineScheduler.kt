package com.twoverse.app.notify

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.twoverse.app.MainActivity
import com.twoverse.app.R
import com.twoverse.app.TwoVerseApp
import com.twoverse.app.domain.Quiet
import com.twoverse.app.domain.RState
import com.twoverse.app.domain.RoutineMessages
import com.twoverse.app.domain.Routine
import com.twoverse.app.domain.Routines
import com.twoverse.app.domain.SoundCategory
import com.twoverse.app.domain.Write
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * Personal routines and what this phone remembers about every routine, kept in one private
 * file per account. Personal routines never leave the phone and another account cannot see them.
 */
class RoutineStore(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; coerceInputValues = true }
    private val listSerializer = ListSerializer(Routine.serializer())
    private val stateSerializer = MapSerializer(String.serializer(), RState.serializer())

    private fun prefs(account: String) =
        context.getSharedPreferences("routines_" + account.replace(Regex("[^A-Za-z0-9_-]"), "_"), Context.MODE_PRIVATE)

    @Synchronized
    fun personal(account: String): List<Routine> = runCatching {
        json.decodeFromString(listSerializer, prefs(account).getString("list", "[]") ?: "[]")
    }.getOrDefault(emptyList())

    @Synchronized
    fun savePersonal(account: String, list: List<Routine>) {
        prefs(account).edit().putString("list", json.encodeToString(listSerializer, list)).commit()
    }

    @Synchronized
    fun states(account: String): Map<String, RState> = runCatching {
        json.decodeFromString(stateSerializer, prefs(account).getString("state", "{}") ?: "{}")
    }.getOrDefault(emptyMap())

    @Synchronized
    fun state(account: String, id: String): RState = states(account)[id] ?: RState()

    @Synchronized
    fun update(account: String, id: String, change: (RState) -> RState) {
        val all = states(account).toMutableMap()
        all[id] = change(all[id] ?: RState())
        prefs(account).edit().putString("state", json.encodeToString(stateSerializer, all)).commit()
    }

    /** Forgets what is known about a routine that no longer exists. */
    @Synchronized
    fun forget(account: String, id: String) {
        val all = states(account).toMutableMap()
        if (all.remove(id) != null) prefs(account).edit().putString("state", json.encodeToString(stateSerializer, all)).commit()
    }

    @Synchronized
    fun quiet(account: String): Quiet {
        val saved = prefs(account).getString("quiet", null) ?: return Quiet()
        return runCatching { json.decodeFromString(Quiet.serializer(), saved) }.getOrDefault(Quiet())
    }

    @Synchronized
    fun setQuiet(account: String, quiet: Quiet) {
        prefs(account).edit().putString("quiet", json.encodeToString(Quiet.serializer(), quiet)).commit()
    }
}

/** Whether this phone will really ring reminders, for the screen to explain and fix. */
data class RoutineHealth(val notifications: Boolean, val exactAlarms: Boolean, val batteryRestricted: Boolean) {
    val allGood get() = notifications && exactAlarms && !batteryRestricted
}

/**
 * Real, system-level scheduling: one exact alarm per routine, set for its next ring only.
 * When it fires the notification is shown and the following ring is set, so nothing depends
 * on Amoria being open. Alarms are rebuilt after a restart, an update, a clock or time-zone
 * change, and by a periodic safety check.
 */
object RoutineScheduler {
    private val lock = Mutex()

    private fun tracked(context: Context) = context.getSharedPreferences("routine_alarms", Context.MODE_PRIVATE)

    fun health(context: Context): RoutineHealth {
        val manager = context.getSystemService(AlarmManager::class.java)
        val power = context.getSystemService(PowerManager::class.java)
        return RoutineHealth(
            notifications = Notifier.allowed(context) && NotificationManagerCompat.from(context).areNotificationsEnabled(),
            exactAlarms = Build.VERSION.SDK_INT < 31 || manager.canScheduleExactAlarms(),
            batteryRestricted = !power.isIgnoringBatteryOptimizations(context.packageName),
        )
    }

    /** The routines this phone must ring: all of its own personal ones plus shared ones addressed to it. */
    private suspend fun mine(app: TwoVerseApp, account: String): Pair<List<Routine>, Boolean> {
        val personal = app.routines.personal(account)
        val spaceOk = app.openCachedSpace()
        val shared = if (spaceOk) {
            val state = app.engine.state.value
            Routines.ringing(state.items, state.slot)
        } else emptyList()
        return (personal + shared) to spaceOk
    }

    private fun pending(context: Context, id: String, at: Long, account: String): PendingIntent {
        val intent = Intent(context, RoutineAlarmReceiver::class.java)
            .setData(Uri.parse("amoria://routine/$id"))
            .putExtra("id", id).putExtra("at", at).putExtra("account", account)
        return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun cancel(context: Context, manager: AlarmManager, id: String) {
        manager.cancel(pending(context, id, 0, ""))
    }

    private fun set(context: Context, manager: AlarmManager, account: String, id: String, at: Long) {
        val target = pending(context, id, at, account)
        val exact = Build.VERSION.SDK_INT < 31 || manager.canScheduleExactAlarms()
        try {
            if (exact) manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, target)
            else manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, target)
        } catch (e: SecurityException) {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, target)
        }
    }

    /**
     * Makes the phone's alarms match the routines exactly: new and changed ones are set, deleted,
     * switched-off and paused ones are cancelled. With [catchUp], rings that should have happened
     * while the phone was off are reported once, as a single quiet notification per routine.
     */
    suspend fun rescheduleAll(app: TwoVerseApp, catchUp: Boolean = false): Unit = lock.withLock {
        val account = app.appearance.lastAccount
        val manager = app.getSystemService(AlarmManager::class.java)
        val prefs = tracked(app)
        val before = prefs.getStringSet("ids", emptySet())!!.toSet()
        if (account.isEmpty()) {
            before.forEach { cancel(app, manager, it.substringAfter(':')) }
            prefs.edit().remove("ids").commit()
            return@withLock
        }
        val (routines, spaceOk) = mine(app, account)
        val zone = ZoneId.systemDefault()
        val now = Instant.now()
        val quiet = app.routines.quiet(account)
        val wanted = mutableSetOf<String>()
        for (routine in routines) {
            if (catchUp) {
                val missed = Routines.missed(routine, app.routines.state(account, routine.id), now, zone, quiet)
                if (missed.isNotEmpty()) {
                    app.routines.update(account, routine.id) { it.copy(lastFired = maxOf(it.lastFired, missed.last()), missed = it.missed + missed.size) }
                    RoutineNotifications.missed(app, routine, missed.size)
                }
            }
            val next = Routines.next(routine, app.routines.state(account, routine.id), now, zone, quiet)
            if (next == null) {
                cancel(app, manager, routine.id)
            } else {
                set(app, manager, account, routine.id, next.at)
                wanted += (if (routine.shared) "s:" else "p:") + routine.id
            }
        }
        // A shared routine may be missing only because the shared records could not be opened; keep its alarm then.
        before.filter { it !in wanted }.forEach {
            if (it.startsWith("p:") || spaceOk) {
                cancel(app, manager, it.substringAfter(':'))
            } else {
                wanted.add(it)
            }
        }
        prefs.edit().putStringSet("ids", wanted).commit()
    }

    fun refresh(app: TwoVerseApp, catchUp: Boolean = false) {
        app.scope.launch { rescheduleAll(app, catchUp) }
    }

    /** Stops every routine alarm of this phone, for a sign-out. Data is kept for the next sign-in. */
    fun cancelAll(context: Context) {
        val manager = context.getSystemService(AlarmManager::class.java)
        val prefs = tracked(context)
        prefs.getStringSet("ids", emptySet())!!.forEach { cancel(context, manager, it.substringAfter(':')) }
        prefs.edit().remove("ids").commit()
    }

    /** Called by the system alarm. Shows the notification once and sets the next alarm. */
    suspend fun onAlarm(app: TwoVerseApp, id: String, at: Long, account: String) {
        if (account != app.appearance.lastAccount) {
            cancelAll(app)
            return
        }
        val (routines, _) = mine(app, account)
        val routine = routines.firstOrNull { it.id == id }
        val state = app.routines.state(account, id)
        val quiet = app.routines.quiet(account)
        val zone = ZoneId.systemDefault()
        val snoozed = at == state.snoozeAt
        val today = LocalDate.now(zone).toString()
        val valid = routine != null && routine.enabled && !state.paused && state.pausedOn != today && (
            if (snoozed) true else Routines.isOccurrence(routine, at, zone) && !Routines.suppressed(state, quiet, at, zone)
            )
        // The key stops a second showing if the system delivers the same alarm twice.
        if (valid && routine != null && app.settings.firstTime("routine:$id:$at")) {
            val text = RoutineNotifications.show(app, account, routine, at, state)
            app.routines.update(account, id) {
                it.copy(lastFired = maxOf(it.lastFired, at), snoozeAt = if (snoozed) 0 else it.snoozeAt, lastMessage = text)
            }
        }
        rescheduleAll(app)
    }
}

object RoutineNotifications {
    private const val DONE = "done"
    private const val MENU_SNOOZE = "menu_snooze"
    private const val SNOOZE = "snooze"
    private const val MENU_MORE = "menu_more"
    private const val SKIP = "skip"
    private const val PAUSE = "pause"

    fun idFor(routineId: String) = "routine:$routineId".hashCode()

    private fun action(app: TwoVerseApp, account: String, id: String, at: Long, title: String, body: String, name: String, minutes: Int = 0): PendingIntent {
        val intent = Intent(app, RoutineActionReceiver::class.java)
            .setData(Uri.parse("amoria://routine-action/$name/$minutes/$id/$at"))
            .putExtra("id", id).putExtra("at", at).putExtra("account", account)
            .putExtra("action", name).putExtra("minutes", minutes)
            .putExtra("title", title).putExtra("body", body)
        return PendingIntent.getBroadcast(app, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun open(app: TwoVerseApp, id: Int): PendingIntent = PendingIntent.getActivity(
        app, id,
        Intent(app, MainActivity::class.java).putExtra(MainActivity.TARGET, "routines")
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** The line shown for a ring: the person's own wording, or a fresh library line that is not the last one used. */
    fun wording(routine: Routine, state: RState): String =
        routine.message.trim().ifEmpty { RoutineMessages.pick(routine.title, routine.style, state.lastMessage) }

    /** Posts the notification for a ring and returns the words used. */
    fun show(app: TwoVerseApp, account: String, routine: Routine, at: Long, state: RState): String {
        val text = wording(routine, state)
        post(app, account, routine.id, at, "${routine.emoji} ${routine.title}".trim(), text, routine.description, menu = "")
        return text
    }

    fun post(app: TwoVerseApp, account: String, id: String, at: Long, title: String, body: String, detail: String = "", menu: String = "") {
        if (!Notifier.allowed(app) || !app.settings.enabled(SoundCategory.REMINDER.id)) return
        val notificationId = idFor(id)
        val shown = if (app.settings.hidePreviews) "Open Amoria to see it" else body
        val builder = NotificationCompat.Builder(app, app.channels.id(SoundCategory.REMINDER))
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(app.accentColour())
            .setContentTitle(title)
            .setContentText(shown)
            .setStyle(NotificationCompat.BigTextStyle().bigText(shown))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(open(app, notificationId))
            .setAutoCancel(true)
            .setOnlyAlertOnce(menu.isNotEmpty())
        if (detail.isNotBlank() && !app.settings.hidePreviews) builder.setSubText(detail.take(60))
        // Android shows at most three buttons, so snooze and the rarer choices sit in small menus.
        when (menu) {
            "snooze" -> listOf(5, 10, 15).forEach {
                builder.addAction(0, "$it min", action(app, account, id, at, title, body, SNOOZE, it))
            }
            "more" -> {
                builder.addAction(0, "30 min", action(app, account, id, at, title, body, SNOOZE, 30))
                    .addAction(0, "Skip this one", action(app, account, id, at, title, body, SKIP))
                    .addAction(0, "Pause today", action(app, account, id, at, title, body, PAUSE))
            }
            else -> builder
                .addAction(0, "✓ Done", action(app, account, id, at, title, body, DONE))
                .addAction(0, "⏰ Snooze", action(app, account, id, at, title, body, MENU_SNOOZE))
                .addAction(0, "⋯ More", action(app, account, id, at, title, body, MENU_MORE))
        }
        app.getSystemService(NotificationManager::class.java).notify(notificationId, builder.build())
    }

    /** One quiet note for rings missed while the phone was off. */
    fun missed(app: TwoVerseApp, routine: Routine, count: Int) {
        if (!Notifier.allowed(app) || !app.settings.enabled(SoundCategory.REMINDER.id)) return
        val text = if (count == 1) "You missed one \"${routine.title}\" reminder while your phone was off."
        else "You missed $count \"${routine.title}\" reminders while your phone was off."
        app.getSystemService(NotificationManager::class.java).notify(
            idFor(routine.id),
            NotificationCompat.Builder(app, app.channels.id(SoundCategory.REMINDER))
                .setSmallIcon(R.drawable.ic_notification).setColor(app.accentColour())
                .setContentTitle("${routine.emoji} ${routine.title}").setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setSilent(true).setAutoCancel(true)
                .setContentIntent(open(app, idFor(routine.id))).build(),
        )
    }

    private fun confirm(app: TwoVerseApp, id: String, title: String, text: String) {
        app.getSystemService(NotificationManager::class.java).notify(
            idFor(id),
            NotificationCompat.Builder(app, app.channels.id(SoundCategory.REMINDER))
                .setSmallIcon(R.drawable.ic_notification).setColor(app.accentColour())
                .setContentTitle(title).setContentText(text)
                .setSilent(true).setAutoCancel(true).setTimeoutAfter(10_000)
                .setContentIntent(open(app, idFor(id))).build(),
        )
    }

    /** Tells the partner who made a shared routine how it was answered. */
    private suspend fun answer(app: TwoVerseApp, id: String, at: Long, state: String): Boolean {
        if (!app.openCachedSpace()) return false
        val shared = app.engine.state.value
        if (shared.items.none { it.id == id && it.kind == "routine" && !it.deleted }) return false
        val slot = shared.slot
        app.apply(listOf(Write("routinelog", Routines.logId(id, at, slot), Routines.logPatch(id, at, slot, state, LocalDate.now()), deleted = false)))
        return true
    }

    suspend fun handle(app: TwoVerseApp, intent: Intent) {
        val id = intent.getStringExtra("id") ?: return
        val at = intent.getLongExtra("at", 0)
        val account = intent.getStringExtra("account").orEmpty()
        val name = intent.getStringExtra("action") ?: return
        val title = intent.getStringExtra("title").orEmpty()
        val body = intent.getStringExtra("body").orEmpty()
        // The buttons only act for the account the notification was made for.
        if (account.isEmpty() || account != app.appearance.lastAccount) return
        val manager = app.getSystemService(NotificationManager::class.java)
        val now = System.currentTimeMillis()
        var shared = false
        when (name) {
            DONE -> {
                app.routines.update(account, id) { it.copy(done = (it.done + at).takeLast(300), snoozeAt = 0) }
                shared = answer(app, id, at, "done")
                manager.cancel(idFor(id))
            }
            MENU_SNOOZE -> post(app, account, id, at, title, body, menu = "snooze")
            MENU_MORE -> post(app, account, id, at, title, body, menu = "more")
            SNOOZE -> {
                val minutes = intent.getIntExtra("minutes", 10).coerceIn(1, 120)
                app.routines.update(account, id) { it.copy(snoozeAt = now + minutes * 60_000L) }
                confirm(app, id, "Snoozed $minutes minutes ⏰", body)
            }
            SKIP -> {
                app.routines.update(account, id) { it.copy(skipped = (it.skipped + at).takeLast(100), snoozeAt = 0) }
                shared = answer(app, id, at, "skipped")
                manager.cancel(idFor(id))
            }
            PAUSE -> {
                app.routines.update(account, id) { it.copy(pausedOn = LocalDate.now().toString(), snoozeAt = 0) }
                confirm(app, id, "Paused for today 🌙", "I'll start again tomorrow.")
            }
        }
        RoutineScheduler.rescheduleAll(app)
        if (shared) withTimeoutOrNull(7_000) { app.syncAndNotify() }
    }
}

class RoutineAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra("id") ?: return
        val at = intent.getLongExtra("at", 0)
        val account = intent.getStringExtra("account").orEmpty()
        val app = context.applicationContext as TwoVerseApp
        val pending = goAsync()
        app.scope.launch {
            try {
                withTimeoutOrNull(9_000) { RoutineScheduler.onAlarm(app, id, at, account) }
            } finally {
                pending.finish()
            }
        }
    }
}

class RoutineActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as TwoVerseApp
        val pending = goAsync()
        app.scope.launch {
            try {
                withTimeoutOrNull(9_000) { RoutineNotifications.handle(app, intent) }
            } finally {
                pending.finish()
            }
        }
    }
}

/** Safety net: re-checks the alarms every half hour and reports rings that were lost. */
class RoutineGuardWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        RoutineScheduler.rescheduleAll(applicationContext as TwoVerseApp, catchUp = true)
        return Result.success()
    }

    companion object {
        fun schedule(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "routine-guard", ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<RoutineGuardWorker>(30, TimeUnit.MINUTES).build(),
            )
        }
    }
}
