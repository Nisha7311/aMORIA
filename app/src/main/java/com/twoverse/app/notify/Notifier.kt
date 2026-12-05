package com.twoverse.app.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.twoverse.app.MainActivity
import com.twoverse.app.R

/** Per-device choices. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun enabled(type: String) = prefs.getBoolean("notify_$type", true)
    fun setEnabled(type: String, on: Boolean) = prefs.edit().putBoolean("notify_$type", on).apply()

    var hidePreviews: Boolean
        get() = prefs.getBoolean("hide_previews", false)
        set(value) = prefs.edit().putBoolean("hide_previews", value).apply()
    var readReceipts: Boolean
        get() = prefs.getBoolean("read_receipts", true)
        set(value) = prefs.edit().putBoolean("read_receipts", value).apply()
    var shareLastSeen: Boolean
        get() = prefs.getBoolean("last_seen", true)
        set(value) = prefs.edit().putBoolean("last_seen", value).apply()
    var blockScreenshots: Boolean
        get() = prefs.getBoolean("secure_screen", false)
        set(value) = prefs.edit().putBoolean("secure_screen", value).apply()
    var currency: String
        get() = prefs.getString("currency", "₹")!!
        set(value) = prefs.edit().putString("currency", value).apply()

    var lastNotice: Long
        get() = prefs.getLong("last_notice", 0)
        set(value) = prefs.edit().putLong("last_notice", value).apply()

    /** True the first time a key is seen, so one event never notifies twice. */
    @Synchronized
    fun firstTime(key: String): Boolean {
        val seen = prefs.getString("shown", "")!!.split('\n').filter { it.isNotEmpty() }
        if (key in seen) return false
        prefs.edit().putString("shown", (seen + key).takeLast(300).joinToString("\n")).commit()
        return true
    }

    var relayUrls: String
        get() = prefs.getString("relay_urls", "")!!
        set(value) = prefs.edit().putString("relay_urls", value).apply()
    var relayUser: String
        get() = prefs.getString("relay_user", "")!!
        set(value) = prefs.edit().putString("relay_user", value).apply()
    var relayPassword: String
        get() = prefs.getString("relay_password", "")!!
        set(value) = prefs.edit().putString("relay_password", value).apply()


    fun forgetAccount() = prefs.edit().remove("last_notice").remove("shown").apply()
}

object Notifier {
    val types = listOf(
        "message" to "Chat messages",
        "love" to "Love notes",
        "reminder" to "Important reminders",
        "expense" to "Expenses and budgets",
        "goal" to "Goal progress",
        "task" to "Tasks",
        "event" to "Events",
        "memory" to "New memories",
        "pinned" to "Pinned messages",
        "call" to "Incoming calls",
    )

    /** The screen currently visible, so its own alerts are not repeated. */
    @Volatile
    var visibleTarget: String? = null

    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        types.forEach { (type, name) ->
            val loud = type in listOf("call", "love", "reminder", "message")
            val channel = NotificationChannel(
                type, name,
                if (loud) NotificationManager.IMPORTANCE_HIGH else NotificationManager.IMPORTANCE_DEFAULT,
            )
            if (type == "call") {
                channel.setSound(
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE).build(),
                )
                channel.enableVibration(true)
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun show(context: Context, key: String, type: String, title: String, body: String, target: String) {
        val settings = Settings(context)
        if (!settings.enabled(type) || !settings.firstTime(key)) return
        if (target == visibleTarget) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED && android.os.Build.VERSION.SDK_INT >= 33
        ) {
            return
        }
        val id = if (type == "call") CALL_ID else key.hashCode()
        val open = PendingIntent.getActivity(
            context, id,
            Intent(context, MainActivity::class.java)
                .putExtra(MainActivity.TARGET, target)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val shown = if (settings.hidePreviews) "Open Amoria to see it" else body
        val builder = NotificationCompat.Builder(context, type)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor((context.applicationContext as com.twoverse.app.TwoVerseApp).accentColour())
            .setContentTitle(title)
            .setContentText(shown)
            .setStyle(NotificationCompat.BigTextStyle().bigText(shown))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        if (type == "call") {
            builder.setCategory(NotificationCompat.CATEGORY_CALL)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setTimeoutAfter(45_000)
        }
        context.getSystemService(NotificationManager::class.java).notify(id, builder.build())
    }

    fun cancelCall(context: Context) =
        context.getSystemService(NotificationManager::class.java).cancel(CALL_ID)

    private const val CALL_ID = 77
}
