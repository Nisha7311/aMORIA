package com.twoverse.app.domain

import com.twoverse.app.data.sync.Item
import com.twoverse.app.data.sync.SyncEngine
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * The full backup: a zip holding "backup.json" (world and history, format 1),
 * "items.json" (every module) and "files/<id>" (media). See docs/BACKUP.md.
 */
object Archive {
    private const val MAX_ENTRY = 26L * 1024 * 1024
    private const val MAX_TOTAL = 2L * 1024 * 1024 * 1024
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val items = ListSerializer(Item.serializer())

    fun write(out: OutputStream, history: String, content: List<Item>, files: Map<String, File>) {
        ZipOutputStream(out).use { zip ->
            fun entry(name: String, body: () -> Unit) {
                zip.putNextEntry(ZipEntry(name))
                body()
                zip.closeEntry()
            }
            entry("backup.json") { zip.write(history.toByteArray()) }
            entry("items.json") { zip.write(json.encodeToString(items, content).toByteArray()) }
            files.forEach { (id, file) ->
                entry("files/${SyncEngine.safe(id)}") { file.inputStream().use { it.copyTo(zip) } }
            }
        }
    }

    data class Contents(val history: String, val items: List<Item>, val files: List<String>)

    /** Unpacks into [directory]. Returns null for anything that is not a TwoVerse archive. */
    fun read(input: InputStream, directory: File): Contents? = runCatching {
        var history: String? = null
        var content: List<Item>? = null
        val files = mutableListOf<String>()
        var total = 0L
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name
                val target = if (name.startsWith("files/")) {
                    // Rejects anything but a plain id, so entries cannot escape the folder.
                    val id = SyncEngine.safe(name.removePrefix("files/"))
                    files += id
                    File(directory, id)
                } else if (name == "backup.json" || name == "items.json") {
                    File(directory, name)
                } else {
                    continue
                }
                var size = 0L
                target.outputStream().use { out ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val count = zip.read(buffer)
                        if (count < 0) break
                        size += count
                        total += count
                        require(size <= MAX_ENTRY && total <= MAX_TOTAL) { "too large" }
                        out.write(buffer, 0, count)
                    }
                }
                if (name == "backup.json") history = target.readText()
                if (name == "items.json") content = json.decodeFromString(items, target.readText())
            }
        }
        val document = history ?: return null
        if (Backups.parse(document) == null) return null
        Contents(document, content ?: return null, files)
    }.getOrNull()

    fun restorePayload(batch: List<Item>): String = json.encodeToString(items, batch)
}
