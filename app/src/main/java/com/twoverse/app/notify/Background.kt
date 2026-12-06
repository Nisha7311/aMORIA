package com.twoverse.app.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.twoverse.app.BuildConfig
import com.twoverse.app.TwoVerseApp
import com.twoverse.app.domain.DueAlarms
import com.twoverse.app.domain.Money
import com.twoverse.app.domain.Plans
import com.twoverse.app.domain.Target
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/** Uploads queued changes and checks for news while the app is closed. */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result =
        if ((applicationContext as TwoVerseApp).backgroundSync()) Result.success() else Result.retry()

    companion object {
        private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        fun schedule(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "periodic-sync", ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES).setConstraints(online).build(),
            )
        }

        fun soon(context: Context) {
            WorkManager.getInstance(context).enqueueUniqueWork(
                "sync-soon", ExistingWorkPolicy.APPEND_OR_REPLACE,
                OneTimeWorkRequestBuilder<SyncWorker>().setConstraints(online).build(),
            )
        }
    }
}

/** Local alarms for tasks, reminders and events. Android may delay them by a few minutes. */
object Alarms {
    private const val KEYS = "alarm_keys"

    fun schedule(context: Context, alarms: List<Plans.Alarm>) {
        val manager = context.getSystemService(AlarmManager::class.java)
        val prefs = context.getSharedPreferences("alarms", Context.MODE_PRIVATE)
        val wanted = alarms.map { it.key }.toSet()
        prefs.getStringSet(KEYS, emptySet())!!.filterNot { it in wanted }.forEach {
            manager.cancel(pending(context, it, null))
        }
        alarms.forEach {
            val exact = Build.VERSION.SDK_INT < 31 || manager.canScheduleExactAlarms()
            if (exact) manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, it.at, pending(context, it.key, it))
            else manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, it.at, pending(context, it.key, it))
        }
        prefs.edit().putStringSet(KEYS, wanted).apply()
    }

    fun refresh(app: TwoVerseApp) {
        val state = app.engine.state.value
        if (state.loaded) {
            val now = Instant.now()
            val zone = ZoneId.systemDefault()
            val reminders = DueAlarms.upcoming(state.items, state.slot, now, zone, app::nameOf) { Money.format(it, app.settings.currency) }
                .map { Plans.Alarm(Target.text(it.target), it.at, "reminder", it.title, it.body, Target.text(it.target)) }
            schedule(app, Plans.alarms(state.items, state.slot, now, zone) + reminders)
        }
    }

    private fun pending(context: Context, key: String, alarm: Plans.Alarm?): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).setData(Uri.parse("twoverse://alarm/$key"))
        if (alarm != null) {
            intent.putExtra("key", "alarm:${alarm.key}:${alarm.at}")
                .putExtra("type", alarm.type).putExtra("title", alarm.title)
                .putExtra("body", alarm.body).putExtra("target", alarm.target)
        }
        return PendingIntent.getBroadcast(
            context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val key = intent.getStringExtra("key") ?: return
        val title = intent.getStringExtra("title") ?: "Reminder"
        val body = intent.getStringExtra("body").orEmpty()
        val screen = intent.getStringExtra("target") ?: "tasks"
        val action = Target.parse(screen)
        if (action == null) {
            Notifier.show(context, key, intent.getStringExtra("type") ?: "reminder", title, body, screen)
            return
        }
        background(context) { ReminderNotifications.deliver(it, action, title, body) }
    }
}

private fun BroadcastReceiver.background(context: Context, work: suspend (TwoVerseApp) -> Unit) {
    val app = context.applicationContext as TwoVerseApp
    val pending = goAsync()
    app.scope.launch {
        try {
            withTimeoutOrNull(9_000) { work(app) }
        } finally {
            pending.finish()
        }
    }
}

/** Alarms are lost on restart; a sync recreates them. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action in listOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_TIME_CHANGED)) {
            context.getSharedPreferences("alarms", Context.MODE_PRIVATE).edit().clear().apply()
            SyncWorker.schedule(context)
            WorkManager.getInstance(context).enqueue(OneTimeWorkRequestBuilder<SyncWorker>().build())
            // Restore alarms from the saved copy at once, even without a connection.
            // (A receiver may call goAsync only once, so both jobs share one block.)
            background(context) {
                if (it.openCachedSpace()) Alarms.refresh(it)
                // Routine alarms are also lost on restart; rebuild them and report anything missed meanwhile.
                RoutineScheduler.rescheduleAll(it, catchUp = true)
            }
        }
    }
}

/** Instant push. Active only in builds configured with a Firebase project. */
object Push {
    val configured: Boolean
        get() = listOf(
            BuildConfig.FIREBASE_APP_ID, BuildConfig.FIREBASE_API_KEY,
            BuildConfig.FIREBASE_PROJECT_ID, BuildConfig.FIREBASE_SENDER_ID,
        ).all { it.isNotBlank() }

    fun start(context: Context) {
        if (!configured || FirebaseApp.getApps(context).isNotEmpty()) return
        FirebaseApp.initializeApp(
            context,
            FirebaseOptions.Builder()
                .setApplicationId(BuildConfig.FIREBASE_APP_ID)
                .setApiKey(BuildConfig.FIREBASE_API_KEY)
                .setProjectId(BuildConfig.FIREBASE_PROJECT_ID)
                .setGcmSenderId(BuildConfig.FIREBASE_SENDER_ID)
                .build(),
        )
    }

    suspend fun currentToken(): String? = if (!configured) null else withTimeoutOrNull(5_000) {
        suspendCancellableCoroutine { waiting ->
            FirebaseMessaging.getInstance().token.addOnCompleteListener {
                waiting.resume(if (it.isSuccessful) it.result else null)
            }
        }
    }

    fun token(onToken: (String) -> Unit) {
        if (configured) FirebaseMessaging.getInstance().token.addOnSuccessListener(onToken)
    }
}

class PushService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        (application as TwoVerseApp).registerPush(token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val data = message.data
        val id = data["id"] ?: return
        val action = Target.parse(data["target"].orEmpty())
        if (action != null) {
            val app = application as TwoVerseApp
            app.scope.launch { ReminderNotifications.deliver(app, action, data["title"] ?: "Amoria", data["body"].orEmpty()) }
        } else Notifier.show(
            this, "notice:$id", data["type"] ?: "message",
            data["title"] ?: "TwoVerse", data["body"].orEmpty(), data["target"] ?: "chat",
        )
        SyncWorker.soon(this)
    }
}
