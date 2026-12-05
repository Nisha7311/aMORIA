package com.twoverse.app.notify

import android.content.ContentResolver
import android.content.Context
import android.media.MediaMetadataRetriever
import android.media.RingtoneManager
import android.net.Uri
import android.provider.OpenableColumns
import com.twoverse.app.domain.BundledSound
import com.twoverse.app.domain.ImportedSound
import com.twoverse.app.domain.SoundRef
import com.twoverse.app.domain.newId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/** Why a chosen file was not imported, in words for the user. */
class SoundProblem(message: String) : Exception(message)

data class PhoneSound(val title: String, val ref: SoundRef.Phone)

/**
 * Every sound that can be chosen. Imported files are copied into Amoria's private
 * storage, so they keep working if the original is moved or deleted.
 */
class SoundLibrary(private val context: Context) {
    private val prefs = context.getSharedPreferences("sound_library", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val _imported = MutableStateFlow(load())
    val imported: StateFlow<List<ImportedSound>> = _imported.asStateFlow()

    private fun load(): List<ImportedSound> =
        prefs.getString("imported", null)
            ?.let { runCatching { json.decodeFromString<List<ImportedSound>>(it) }.getOrNull() }
            .orEmpty()
            .filter { ImportedSound.isFileName(it.fileName) && file(it.fileName).exists() }

    @Synchronized
    private fun keep(sounds: List<ImportedSound>) {
        prefs.edit().putString("imported", json.encodeToString(sounds)).commit()
        _imported.value = sounds
    }

    private fun file(name: String) = File(folder(context), name)

    private fun find(id: String) = _imported.value.firstOrNull { it.id == id }

    suspend fun import(source: Uri): ImportedSound = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        var name = ""
        resolver.query(source, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) name = it.getString(0).orEmpty()
        }
        val extension = ImportedSound.extensionFor(name, resolver.getType(source).orEmpty())
            ?: throw SoundProblem("Choose an MP3, M4A, AAC, WAV, OGG, OPUS or FLAC file.")
        val sound = ImportedSound(newId(), ImportedSound.title(name), extension)
        val target = file(sound.fileName)
        try {
            val input = resolver.openInputStream(source) ?: throw SoundProblem("That file could not be read.")
            input.use { from ->
                target.outputStream().use { to ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val count = from.read(buffer)
                        if (count < 0) break
                        total += count
                        if (total > ImportedSound.MAX_BYTES) throw SoundProblem("That file is over 10 MB.")
                        to.write(buffer, 0, count)
                    }
                }
            }
            if (!playable(target)) throw SoundProblem("This phone cannot play that file as audio.")
        } catch (e: Exception) {
            target.delete()
            throw e as? SoundProblem ?: SoundProblem("That file could not be read.")
        }
        keep(_imported.value + sound)
        sound
    }

    private fun playable(file: File): Boolean {
        val reader = MediaMetadataRetriever()
        return try {
            reader.setDataSource(file.path)
            reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes" &&
                reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) != "yes" &&
                (reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0) > 0
        } catch (e: RuntimeException) {
            false
        } finally {
            reader.release()
        }
    }

    fun delete(sound: ImportedSound) {
        keep(_imported.value.filterNot { it.id == sound.id })
        file(sound.fileName).delete()
    }

    /** The phone's current ringtone or notification sound, whatever it is set to. */
    fun phoneDefault(ringtone: Boolean): Uri = RingtoneManager.getDefaultUri(type(ringtone))

    /** An address Android can play, including from outside the app. A missing file gives the default. */
    fun uri(ref: SoundRef, ringtone: Boolean): Uri = when (ref) {
        SoundRef.Default -> phoneDefault(ringtone)
        is SoundRef.Bundled -> Uri.parse("${ContentResolver.SCHEME_ANDROID_RESOURCE}://${context.packageName}/raw/${ref.name}")
        is SoundRef.Imported -> find(ref.id)?.let { Uri.parse("content://${context.packageName}.sounds/${it.fileName}") }
            ?: phoneDefault(ringtone)
        is SoundRef.Phone -> Uri.parse(ref.uri)
    }

    fun title(ref: SoundRef, ringtone: Boolean): String = when (ref) {
        SoundRef.Default -> if (ringtone) "Phone's default ringtone" else "Phone's default notification sound"
        is SoundRef.Bundled -> BundledSound.entries.firstOrNull { it.resource == ref.name }?.label ?: "Amoria tone"
        is SoundRef.Imported -> find(ref.id)?.name ?: "Missing file (default is used)"
        is SoundRef.Phone -> runCatching { RingtoneManager.getRingtone(context, Uri.parse(ref.uri))?.getTitle(context) }
            .getOrNull() ?: "Phone sound"
    }

    fun extension(ref: SoundRef): String = when (ref) {
        is SoundRef.Imported -> find(ref.id)?.extension ?: "wav"
        else -> "wav"
    }

    /** The ringtones or notification sounds installed on this phone. */
    suspend fun phoneSounds(ringtone: Boolean): List<PhoneSound> = withContext(Dispatchers.IO) {
        runCatching {
            val manager = RingtoneManager(context).apply { setType(type(ringtone)) }
            val cursor = manager.cursor
            val found = mutableListOf<PhoneSound>()
            while (cursor.moveToNext()) {
                val title = cursor.getString(RingtoneManager.TITLE_COLUMN_INDEX)
                found += PhoneSound(title, SoundRef.Phone(manager.getRingtoneUri(cursor.position).toString()))
            }
            found.distinctBy { it.ref.uri }
        }.getOrDefault(emptyList())
    }

    private fun type(ringtone: Boolean) = if (ringtone) RingtoneManager.TYPE_RINGTONE else RingtoneManager.TYPE_NOTIFICATION

    companion object {
        fun folder(context: Context) = File(context.filesDir, "sounds").apply { mkdirs() }
    }
}
