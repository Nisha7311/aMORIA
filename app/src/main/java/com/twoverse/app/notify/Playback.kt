package com.twoverse.app.notify

import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** At most one sound at a time, releasing the player and audio focus when it ends. Main thread only. */
class SoundPlayer(private val context: Context) {
    private var player: MediaPlayer? = null
    private var focus: AudioFocusRequest? = null
    private val _playing = MutableStateFlow<String?>(null)

    /** The key passed to [play] while that sound is audible. */
    val playing: StateFlow<String?> = _playing.asStateFlow()

    /** Plays [uri], or [fallback] if it cannot be opened. False if neither works. */
    fun play(key: String, uri: Uri, fallback: Uri, ringtone: Boolean, volume: Float, loop: Boolean = false): Boolean {
        stop()
        val attributes = AudioAttributes.Builder()
            .setUsage(if (ringtone) AudioAttributes.USAGE_NOTIFICATION_RINGTONE else AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val next = open(uri, attributes, volume, loop) ?: open(fallback, attributes, volume, loop) ?: return false
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(attributes).build()
        context.getSystemService(AudioManager::class.java).requestAudioFocus(request)
        focus = request
        player = next
        next.setOnCompletionListener { if (player === it) stop() }
        next.setOnErrorListener { failed, _, _ -> if (player === failed) stop(); true }
        next.start()
        _playing.value = key
        return true
    }

    private fun open(uri: Uri, attributes: AudioAttributes, volume: Float, loop: Boolean): MediaPlayer? {
        val next = MediaPlayer()
        return try {
            next.setAudioAttributes(attributes)
            next.setDataSource(context, uri)
            next.isLooping = loop
            val level = volume.coerceIn(0f, 1f)
            next.setVolume(level, level)
            next.prepare()
            next
        } catch (e: Exception) {
            next.release()
            null
        }
    }

    fun stop() {
        player?.let {
            runCatching { it.stop() }
            it.release()
        }
        player = null
        focus?.let { context.getSystemService(AudioManager::class.java).abandonAudioFocusRequest(it) }
        focus = null
        _playing.value = null
    }
}

/** Ringing while Amoria is on screen. It obeys the phone's silent, vibrate and Do Not Disturb settings. */
class Ringer(private val context: Context) {
    private val player = SoundPlayer(context)
    private var vibrating = false

    private val vibrator: Vibrator
        get() = if (Build.VERSION.SDK_INT >= 31) context.getSystemService(VibratorManager::class.java).defaultVibrator
        else @Suppress("DEPRECATION") (context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator)

    /** [uri] is null when sound is switched off for this kind of call. */
    fun start(uri: Uri?, fallback: Uri, volume: Float, vibrate: Boolean) {
        stop()
        val mode = context.getSystemService(AudioManager::class.java).ringerMode
        val filter = context.getSystemService(NotificationManager::class.java).currentInterruptionFilter
        if (filter == NotificationManager.INTERRUPTION_FILTER_NONE || filter == NotificationManager.INTERRUPTION_FILTER_ALARMS) return
        if (uri != null && mode == AudioManager.RINGER_MODE_NORMAL) {
            player.play("ring", uri, fallback, ringtone = true, volume = volume, loop = true)
        }
        if (vibrate && mode != AudioManager.RINGER_MODE_SILENT) {
            val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE).build()
            @Suppress("DEPRECATION")
            vibrator.vibrate(VibrationEffect.createWaveform(SoundChannels.RING_PATTERN, 0), attributes)
            vibrating = true
        }
    }

    fun stop() {
        player.stop()
        if (vibrating) vibrator.cancel()
        vibrating = false
    }
}
