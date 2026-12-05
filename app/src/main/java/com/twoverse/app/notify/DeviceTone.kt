package com.twoverse.app.notify

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings as SystemSettings
import android.webkit.MimeTypeMap
import com.twoverse.app.domain.SoundRef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Changes the sound the whole phone uses. This affects every app, so it only happens
 * on request, and only after the user allows "Modify system settings" for Amoria.
 */
object DeviceTone {
    fun allowed(context: Context) = SystemSettings.System.canWrite(context)

    fun permissionScreen(context: Context) = Intent(
        SystemSettings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}"),
    )

    /** Returns what happened, for the user. */
    suspend fun set(context: Context, library: SoundLibrary, ref: SoundRef, ringtone: Boolean): String = withContext(Dispatchers.IO) {
        val what = if (ringtone) "ringtone" else "notification sound"
        if (!allowed(context)) return@withContext "Android has not allowed Amoria to change phone settings."
        try {
            val uri = when (ref) {
                SoundRef.Default -> return@withContext "That is already the phone's own $what."
                is SoundRef.Phone -> Uri.parse(ref.uri)
                else -> {
                    if (Build.VERSION.SDK_INT < 29) {
                        return@withContext "On this Android version, only the phone's own sounds can be made the phone $what."
                    }
                    publish(context, library, ref, ringtone)
                }
            }
            val type = if (ringtone) RingtoneManager.TYPE_RINGTONE else RingtoneManager.TYPE_NOTIFICATION
            RingtoneManager.setActualDefaultRingtoneUri(context, type, uri)
            "Set as this phone's $what."
        } catch (e: Exception) {
            "This phone did not accept that sound as its $what."
        }
    }

    /** The phone cannot read Amoria's files, so a copy goes into the phone's sound folders. */
    @androidx.annotation.RequiresApi(29)
    private fun publish(context: Context, library: SoundLibrary, ref: SoundRef, ringtone: Boolean): Uri {
        val resolver = context.contentResolver
        val saved = context.getSharedPreferences("device_tones", Context.MODE_PRIVATE)
        val key = "${if (ringtone) "ring" else "note"}:${ref.text}"
        saved.getString(key, null)?.let(Uri::parse)?.let { old ->
            if (runCatching { resolver.openInputStream(old)?.use { true } }.getOrNull() == true) return old
        }
        val extension = library.extension(ref)
        val name = library.title(ref, ringtone).replace(Regex("[^A-Za-z0-9 _-]"), "_")
        val folder = if (ringtone) Environment.DIRECTORY_RINGTONES else Environment.DIRECTORY_NOTIFICATIONS
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, "Amoria - $name.$extension")
            put(MediaStore.Audio.Media.MIME_TYPE, MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension) ?: "audio/*")
            put(MediaStore.Audio.Media.RELATIVE_PATH, "$folder/Amoria")
            put(MediaStore.Audio.Media.IS_RINGTONE, ringtone)
            put(MediaStore.Audio.Media.IS_NOTIFICATION, !ringtone)
            put(MediaStore.Audio.Media.IS_PENDING, 1)
        }
        val target = resolver.insert(MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)
            ?: error("not saved")
        try {
            resolver.openInputStream(library.uri(ref, ringtone))!!.use { from ->
                resolver.openOutputStream(target)!!.use { to -> from.copyTo(to) }
            }
            resolver.update(target, ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            resolver.delete(target, null, null)
            throw e
        }
        saved.edit().putString(key, target.toString()).apply()
        return target
    }
}
