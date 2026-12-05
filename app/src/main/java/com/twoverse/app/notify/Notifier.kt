package com.twoverse.app.notify

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.twoverse.app.MainActivity
import com.twoverse.app.R
import com.twoverse.app.TwoVerseApp
import com.twoverse.app.domain.SoundCategory

/** Per-device choices. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** Whether this kind of notification is shown at all. Newer kinds follow the older one they came from. */
    fun enabled(type: String): Boolean {
        val earlier = when (type) {
            "call_video" -> "call"
            "missed" -> "message"
            else -> null
        }
        return prefs.getBoolean("notify_$type", earlier == null || prefs.getBoolean("notify_$earlier", true))
    }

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
    /** The screen currently open, so its own alerts are not repeated while it is in front. */
    @Volatile
    var visibleTarget: String? = null

    fun createChannels(context: Context) {
        val app = context.applicationContext as TwoVerseApp
        app.channels.apply(app.sounds.prefs.value)
    }

    fun allowed(context: Context) = android.os.Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun show(context: Context, key: String, type: String, title: String, body: String, target: String) {
        val app = context.applicationContext as TwoVerseApp
        val category = SoundCategory.forNotice(type, body)
        if (!app.settings.enabled(category.id) || !app.settings.firstTime(key)) return
        val visible = app.visibility.visible.value
        if (visible && target == visibleTarget) return
        // With Amoria in front, a call rings on the call screen; a notification would ring twice.
        if (category.ringtone && visible) {
            app.checkCalls()
            return
        }
        if (!allowed(context)) return
        if (category.ringtone) ringing(app, category, title, body)
        else post(app, category, key.hashCode(), title, body, target)
    }

    /** Rings through Android while Amoria is not in front. One call has one notification. */
    fun ringing(app: TwoVerseApp, category: SoundCategory, title: String, body: String) {
        if (!app.settings.enabled(category.id) || !allowed(app)) return
        val manager = app.getSystemService(NotificationManager::class.java)
        if (manager.activeNotifications.any { it.id == CALL_ID }) return
        post(app, category, CALL_ID, title, body, "call")
    }

    /** Sends a sample through the real channel. Returns why nothing will appear, if so. */
    fun test(app: TwoVerseApp, category: SoundCategory): String? {
        val manager = app.getSystemService(NotificationManager::class.java)
        if (!allowed(app) || !manager.areNotificationsEnabled()) return "Allow Amoria's notifications first."
        if (app.channels.channel(category)?.importance == NotificationManager.IMPORTANCE_NONE) {
            return "This kind is blocked in Android settings."
        }
        post(app, category, TEST_ID, "Test: ${category.label}", "This is how it will sound.", "chat", ringFor = 12_000)
        return null
    }

    private fun post(
        app: TwoVerseApp, category: SoundCategory, id: Int, title: String, body: String, target: String,
        ringFor: Long = 45_000,
    ) {
        val open = PendingIntent.getActivity(
            app, id,
            Intent(app, MainActivity::class.java)
                .putExtra(MainActivity.TARGET, target)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val shown = if (app.settings.hidePreviews) "Open Amoria to see it" else body
        val builder = NotificationCompat.Builder(app, app.channels.id(category))
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(app.accentColour())
            .setContentTitle(title)
            .setContentText(shown)
            .setStyle(NotificationCompat.BigTextStyle().bigText(shown))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        if (category.ringtone) {
            builder.setCategory(NotificationCompat.CATEGORY_CALL)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setTimeoutAfter(ringFor)
        }
        val notification = builder.build()
        // A call keeps ringing until it is opened, dismissed, answered elsewhere or times out.
        if (category.ringtone) notification.flags = notification.flags or Notification.FLAG_INSISTENT
        app.getSystemService(NotificationManager::class.java).notify(id, notification)
    }

    fun cancelCall(context: Context) =
        context.getSystemService(NotificationManager::class.java).cancel(CALL_ID)

    private const val CALL_ID = 77
    private const val TEST_ID = 78
}
