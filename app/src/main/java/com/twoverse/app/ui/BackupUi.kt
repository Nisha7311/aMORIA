package com.twoverse.app.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.twoverse.app.TwoVerseApp
import com.twoverse.app.data.sync.Item
import com.twoverse.app.domain.Archive
import com.twoverse.app.domain.Backups
import com.twoverse.app.domain.file
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.time.LocalDate

/** Uses the system file picker, so no storage permission is needed. */
@Composable
fun SaveBackupButton(app: TwoVerseApp, viewModel: AppViewModel, enabled: Boolean) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) {
            var missing = 0
            viewModel.saveBackup(note = { if (missing > 0) " $missing files were not available and are not included." else "" }) { history ->
                missing = saveArchive(app, uri, history)
            }
        }
    }
    RoyalButton(onClick = { picker.launch("amoria-backup-${LocalDate.now()}.zip") }, enabled = enabled) {
        Text("Save a backup")
    }
}

@Composable
fun RestoreBackupButton(app: TwoVerseApp, viewModel: AppViewModel, enabled: Boolean) {
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        chosen = uri?.toString()
    }
    RoyalOutlined(onClick = { picker.launch(arrayOf("*/*")) }, enabled = enabled) { Text("Restore from backup") }
    chosen?.let { target ->
        ThemedDialog(
            onDismissRequest = { chosen = null },
            title = { Text("Restore this backup?") },
            text = { Text("Its records are added to your shared world and the world takes the backup's name, for both of you. Existing records are not changed or deleted.") },
            confirmButton = {
                TextButton(onClick = {
                    chosen = null
                    restoreArchive(app, viewModel, Uri.parse(target))
                }) { Text("Restore") }
            },
            dismissButton = { TextButton(onClick = { chosen = null }) { Text("Cancel") } },
        )
    }
}

@Composable
fun SignOutButton(viewModel: AppViewModel, enabled: Boolean, unsent: Int = 0) {
    var asking by rememberSaveable { mutableStateOf(false) }
    RoyalOutlined(onClick = { asking = true }, enabled = enabled) { Text("Sign out") }
    if (asking) {
        ThemedDialog(
            onDismissRequest = { asking = false },
            title = { Text("Sign out?") },
            text = {
                Text(
                    (if (unsent > 0) "WARNING: $unsent changes have not reached the server and will be lost. " else "") +
                        "This removes your saved data from this phone. Save a backup first if the server may be unavailable.",
                )
            },
            confirmButton = {
                TextButton(onClick = { asking = false; viewModel.signOut() }) { Text("Sign out") }
            },
            dismissButton = { TextButton(onClick = { asking = false }) { Text("Cancel") } },
        )
    }
}

/** Returns how many referenced files could not be included. */
private suspend fun saveArchive(app: TwoVerseApp, uri: Uri, history: String): Int = withContext(Dispatchers.IO) {
    app.engine.sync()
    val items: List<Item> = app.engine.state.value.items
    val wanted = items.mapNotNull { it.file()?.id }.distinct()
    val files = LinkedHashMap<String, File>()
    wanted.forEach { id -> app.engine.fetch(id)?.let { files[id] = it } }
    val stream = app.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("cannot open file")
    stream.use { Archive.write(it, history, items, files) }
    wanted.size - files.size
}

private fun restoreArchive(app: TwoVerseApp, viewModel: AppViewModel, uri: Uri) {
    val folder = File(app.cacheDir, "restore")
    var contents: Archive.Contents? = null
    viewModel.restoreBackup(
        read = {
            withContext(Dispatchers.IO) {
                folder.deleteRecursively()
                folder.mkdirs()
                val stream = app.contentResolver.openInputStream(uri) ?: throw IOException("cannot open file")
                contents = stream.use { Archive.read(it, folder) }
                // An empty document fails validation and is reported as not a backup.
                // Backups made by version 0.1 were a single JSON file.
                contents?.history ?: app.contentResolver.openInputStream(uri)!!.use { readText(it) }
            }
        },
        content = {
            val archive = contents ?: return@restoreBackup 0
            withContext(Dispatchers.IO) {
                val byFile = archive.items.mapNotNull { it.file() }.associateBy { it.id }
                archive.files.forEach { id ->
                    val target = app.engine.mediaFile(id)
                    if (!target.exists()) File(folder, id).copyTo(target)
                    app.engine.queueUpload(id, byFile[id]?.mime ?: "application/octet-stream")
                }
            }
            var added = 0
            archive.items.filter { it.kind != "receipt" }.chunked(200).forEach { added += app.backend.restoreItems(Archive.restorePayload(it)) }
            app.syncAndNotify()
            folder.deleteRecursively()
            added
        },
    )
}

/** Returns an empty string for oversized files, which then fail backup validation. */
private fun readText(input: InputStream): String {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (true) {
        val count = input.read(buffer)
        if (count < 0) return out.toString("UTF-8")
        out.write(buffer, 0, count)
        if (out.size() > Backups.MAX_BYTES) return ""
    }
}
