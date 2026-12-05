package com.twoverse.app.notify

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import com.twoverse.app.domain.ChannelPlan
import com.twoverse.app.domain.SoundCategory
import com.twoverse.app.domain.SoundPrefs
import com.twoverse.app.domain.SoundRef

/**
 * Android fixes a notification channel's sound and vibration when it is created, so a
 * new choice replaces the channel. The importance the user set in Android (including
 * "blocked") is carried over.
 */
class SoundChannels(private val context: Context, private val library: SoundLibrary) {
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val prefs = context.getSharedPreferences("sound_channels", Context.MODE_PRIVATE)

    private fun revision(category: SoundCategory) = prefs.getInt("rev_${category.id}", 0)

    fun id(category: SoundCategory): String = ChannelPlan.id(category, revision(category))

    fun channel(category: SoundCategory): NotificationChannel? = manager.getNotificationChannel(id(category))

    @Synchronized
    fun apply(sounds: SoundPrefs) {
        SoundCategory.entries.forEach { category ->
            val choice = sounds.choice(category)
            val wanted = ChannelPlan.signature(choice)
            val current = revision(category)
            val next = ChannelPlan.revision(category, current, prefs.getString("sig_${category.id}", null), wanted)
            val old = channel(category)
            if (old == null || next != current) {
                val importance = old?.importance
                    ?: if (category.loud) NotificationManager.IMPORTANCE_HIGH else NotificationManager.IMPORTANCE_DEFAULT
                val channel = NotificationChannel(ChannelPlan.id(category, next), category.label, importance)
                val attributes = AudioAttributes.Builder()
                    .setUsage(if (category.ringtone) AudioAttributes.USAGE_NOTIFICATION_RINGTONE else AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                if (choice.soundOn) channel.setSound(library.uri(SoundRef.parse(choice.sound), category.ringtone), attributes)
                else channel.setSound(null, null)
                channel.enableVibration(choice.vibrate)
                if (choice.vibrate) channel.vibrationPattern = if (category.ringtone) RING_PATTERN else NOTICE_PATTERN
                manager.createNotificationChannel(channel)
                if (old != null && old.id != channel.id) manager.deleteNotificationChannel(old.id)
            }
            prefs.edit().putInt("rev_${category.id}", next).putString("sig_${category.id}", wanted).commit()
        }
    }

    /** What Android's own settings changed, if its channel no longer matches the choice made in Amoria. */
    fun systemOverride(category: SoundCategory, sounds: SoundPrefs): String? {
        val channel = channel(category) ?: return null
        if (!manager.areNotificationsEnabled()) return "All Amoria notifications are off in Android settings."
        if (channel.importance == NotificationManager.IMPORTANCE_NONE) return "Blocked in Android settings."
        val choice = sounds.choice(category)
        val expected = if (choice.soundOn) library.uri(SoundRef.parse(choice.sound), category.ringtone) else null
        return when {
            channel.sound != expected -> "The sound was changed in Android settings; Android's choice is used."
            channel.importance < NotificationManager.IMPORTANCE_DEFAULT && choice.soundOn -> "Set to silent in Android settings."
            else -> null
        }
    }

    companion object {
        val RING_PATTERN = longArrayOf(0, 800, 600, 800, 600)
        val NOTICE_PATTERN = longArrayOf(0, 250, 180, 250)
    }
}
