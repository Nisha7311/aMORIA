package com.twoverse.app.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import coil.decode.VideoFrameDecoder
import coil.request.ImageRequest
import com.twoverse.app.data.sync.SyncEngine
import com.twoverse.app.domain.SharedFile
import com.twoverse.app.domain.newId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

const val MAX_FILE = 25L * 1024 * 1024

class TooLarge : IOException("too large")

/** Copies a picked file into the app, shrinking large photos, and queues its upload. */
suspend fun importFile(context: Context, engine: SyncEngine, uri: Uri): SharedFile = withContext(Dispatchers.IO) {
    val resolver = context.contentResolver
    var name = uri.lastPathSegment ?: "file"
    resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
        if (it.moveToFirst()) it.getString(0)?.let { shown -> name = shown }
    }
    var mime = resolver.getType(uri) ?: "application/octet-stream"
    val id = newId()
    val target = engine.mediaFile(id)
    try {
        if (mime.startsWith("image/") && mime != "image/gif" && Build.VERSION.SDK_INT >= 28) {
            val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val longest = maxOf(info.size.width, info.size.height)
                if (longest > 1600) {
                    decoder.setTargetSize(info.size.width * 1600 / longest, info.size.height * 1600 / longest)
                }
            }
            val png = mime == "image/png" || mime == "image/webp"
            target.outputStream().use {
                bitmap.compress(if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 82, it)
            }
            mime = if (png) "image/png" else "image/jpeg"
        } else {
            val input = resolver.openInputStream(uri) ?: throw IOException("cannot open")
            input.use { source ->
                target.outputStream().use { out ->
                    val buffer = ByteArray(32 * 1024)
                    var total = 0L
                    while (true) {
                        val count = source.read(buffer)
                        if (count < 0) break
                        total += count
                        if (total > MAX_FILE) throw TooLarge()
                        out.write(buffer, 0, count)
                    }
                }
            }
        }
        if (target.length() > MAX_FILE) throw TooLarge()
    } catch (e: Exception) {
        target.delete()
        throw e
    }
    engine.queueUpload(id, mime)
    SharedFile(id, name.take(120), mime, target.length())
}

/** Returns a function that opens the system picker and imports the chosen file. */
@Composable
fun rememberFilePicker(space: Space, onPicked: (SharedFile) -> Unit): (Array<String>) -> Unit {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current.applicationContext
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch { attach(context, space, uri, onPicked) }
    }
    return { types -> launcher.launch(types) }
}

suspend fun attach(context: Context, space: Space, uri: Uri, onPicked: (SharedFile) -> Unit) {
    try {
        onPicked(importFile(context, space.app.engine, uri))
    } catch (e: CancellationException) {
        throw e
    } catch (e: TooLarge) {
        space.toast("That file is over 25 MB, the limit for free storage.")
    } catch (e: Exception) {
        space.toast("That file could not be read.")
    }
}

fun exportUri(context: Context, source: File, name: String): Uri {
    val folder = File(context.cacheDir, "shared").apply { mkdirs() }
    val safe = name.replace(Regex("[^A-Za-z0-9._ -]"), "_").takeLast(80).trimStart('.').ifEmpty { "file" }
    val copy = File(folder, safe)
    source.copyTo(copy, overwrite = true)
    return FileProvider.getUriForFile(context, "${context.packageName}.files", copy)
}

private fun openExternally(space: Space, context: Context, file: File, shared: SharedFile) {
    try {
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(exportUri(context, file, shared.name), shared.mime)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
        )
    } catch (e: ActivityNotFoundException) {
        space.toast("No app on this phone can open this file.")
    }
}

/** Shows a shared photo, GIF, video, voice note or document. */
@Composable
fun SharedMedia(space: Space, shared: SharedFile, modifier: Modifier = Modifier, voiceSeconds: Long = 0) {
    var attempt by remember { mutableStateOf(0) }
    var file by remember(shared.id) { mutableStateOf<File?>(null) }
    LaunchedEffect(shared.id, attempt, space.state.offline) {
        if (file == null) file = runCatching { space.app.engine.fetch(shared.id) }.getOrNull()
    }
    val context = LocalContext.current
    val ready = file
    var full by remember { mutableStateOf(false) }
    when {
        ready == null -> TextButton(onClick = { attempt++ }) { Text("⏳ ${shared.name} (tap to retry)") }
        shared.mime.startsWith("audio/") -> VoiceNote(ready, voiceSeconds)
        shared.mime.startsWith("image/") || shared.mime.startsWith("video/") -> Box(modifier.clickable { full = true }) {
            val request = ImageRequest.Builder(context).data(ready)
            // Stored files have no extension, so videos must name their decoder.
            if (shared.mime.startsWith("video/")) request.decoderFactory(VideoFrameDecoder.Factory())
            AsyncImage(request.build(), shared.name, Modifier.fillMaxWidth().heightIn(min = 80.dp, max = 240.dp), contentScale = ContentScale.Crop)
            if (shared.mime.startsWith("video/")) Text("▶️", Modifier.align(Alignment.Center))
        }
        else -> RoyalOutlined(onClick = { openExternally(space, context, ready, shared) }) { Text("📄 ${shared.name}") }
    }
    if (full && ready != null) {
        Dialog(onDismissRequest = { full = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Box(Modifier.fillMaxSize().clickable { full = false }, Alignment.Center) {
                if (shared.mime.startsWith("video/")) {
                    AndroidView(
                        factory = {
                            VideoView(it).apply {
                                setVideoPath(ready.path)
                                setMediaController(MediaController(it).also { bar -> bar.setAnchorView(this) })
                                start()
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    AsyncImage(ready, shared.name, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                }
                TextButton(onClick = { openExternally(space, context, ready, shared) }, Modifier.align(Alignment.BottomCenter)) {
                    Text("Open in another app")
                }
            }
        }
    }
}

@Composable
private fun VoiceNote(file: File, seconds: Long) {
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    fun stop() {
        player?.release()
        player = null
    }
    DisposableEffect(file) { onDispose { stop() } }
    RoyalOutlined(onClick = {
        if (player != null) {
            stop()
        } else {
            player = runCatching {
                MediaPlayer().apply {
                    setDataSource(file.path)
                    setOnCompletionListener { stop() }
                    prepare()
                    start()
                }
            }.getOrNull()
        }
    }) { Text("${if (player == null) "▶️" else "⏹"} Voice message ${seconds / 60}:${"%02d".format(seconds % 60)}") }
}

class VoiceRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var file: File? = null
    private var startedAt = 0L

    fun start(): Boolean = runCatching {
        val target = File(context.cacheDir, "voice-${newId()}.m4a")
        @Suppress("DEPRECATION")
        val next = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else MediaRecorder()
        next.setAudioSource(MediaRecorder.AudioSource.MIC)
        next.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        next.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        next.setAudioEncodingBitRate(48_000)
        next.setAudioSamplingRate(44_100)
        next.setMaxDuration(5 * 60_000)
        next.setOutputFile(target.path)
        next.prepare()
        next.start()
        recorder = next
        file = target
        startedAt = System.currentTimeMillis()
    }.isSuccess

    /** Returns the recording and its length, or null if it was too short to keep. */
    fun stop(keep: Boolean): Pair<File, Int>? {
        val active = recorder ?: return null
        recorder = null
        val ok = runCatching { active.stop() }.isSuccess
        active.release()
        val result = file ?: return null
        if (!keep || !ok) {
            result.delete()
            return null
        }
        return result to ((System.currentTimeMillis() - startedAt) / 1000).toInt().coerceAtLeast(1)
    }
}

suspend fun importVoice(engine: SyncEngine, recording: File): SharedFile = withContext(Dispatchers.IO) {
    val id = newId()
    recording.copyTo(engine.mediaFile(id))
    recording.delete()
    engine.queueUpload(id, "audio/mp4")
    SharedFile(id, "voice.m4a", "audio/mp4", engine.mediaFile(id).length())
}
