package com.twoverse.app.ui

import android.Manifest
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import com.twoverse.app.R
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.twoverse.app.data.sync.Item
import com.twoverse.app.domain.ButtonShape
import com.twoverse.app.domain.Chat
import com.twoverse.app.domain.Colour
import com.twoverse.app.domain.file
import com.twoverse.app.domain.flag
import com.twoverse.app.domain.live
import com.twoverse.app.domain.long
import com.twoverse.app.domain.newId
import com.twoverse.app.domain.patchOf
import com.twoverse.app.domain.text
import com.twoverse.app.notify.Notifier
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private fun messageTime(message: Item) = Instant.ofEpochMilli(message.long("at")).atZone(ZoneId.systemDefault())
private val clock = DateTimeFormatter.ofPattern("h:mm a")

private fun presence(value: String?): String {
    val seen = runCatching { OffsetDateTime.parse(value).toInstant() }.getOrNull() ?: return ""
    return if (Duration.between(seen, Instant.now()).seconds < 75) "Online now"
    else "Last seen ${formatTime(value!!)}"
}

private fun preview(message: Item): String =
    if (message.deleted) "Deleted message" else message.text("text").ifEmpty { "📎 ${message.file()?.name.orEmpty()}" }

@Composable
fun ChatScreen(space: Space, onCall: (video: Boolean) -> Unit) {
    val messages = Chat.messages(space.items).asReversed()
    val byId = messages.associateBy { it.id }
    val reactions = space.items.live("reaction").groupBy { it.text("message") }
    val partnerReceipt = Chat.receipt(space.items, space.state.coupleId, space.snapshot.partner?.slot ?: 0)
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()

    var draft by rememberSaveable { mutableStateOf("") }
    var replyTo by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var panel by rememberSaveable { mutableStateOf("") }
    var search by rememberSaveable { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf<String?>(null) }
    var composing by rememberSaveable { mutableStateOf(false) }

    var mode by rememberSaveable { mutableStateOf("all") }

    DisposableEffect(Unit) {
        Notifier.visibleTarget = "chat"
        onDispose { Notifier.visibleTarget = null }
    }
    LaunchedEffect(Chat.latestFrom(space.items, space.mySlot)) { space.markRead() }
    LaunchedEffect(messages.firstOrNull()?.id) {
        if (list.firstVisibleItemIndex < 3) list.scrollToItem(0)
    }

    fun jumpTo(id: String) {
        search = null
        mode = "all"
        val index = messages.indexOfFirst { it.id == id }
        if (index >= 0) scope.launch { list.scrollToItem(index) }
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
        val status = presence(space.state.partnerSeen)
        Text("Our Love Story 💕", Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp), lineHeight = 40.sp, fontFamily = Script, fontWeight = FontWeight.Bold, fontSize = 30.sp, color = Cream, textAlign = TextAlign.Center)
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp).royalGlass(26).padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(space, space.snapshot.partner?.slot ?: 0, 40.dp, online = status == "Online now" && !space.state.offline)
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Text("${space.partnerName} 💙", style = MaterialTheme.typography.titleMedium, color = Cream, maxLines = 1)
                Hint(if (space.state.offline) "Offline · will send later" else status)
            }
            listOf("📞" to { onCall(false) }, "📹" to { onCall(true) }, "🔍" to { search = if (search == null) "" else null }).forEach { (icon, action) ->
                Text(icon, Modifier.clickable(onClick = action).padding(9.dp), fontSize = 20.sp)
            }
        }
        Box(Modifier.padding(horizontal = 12.dp)) {
            Chips(listOf("all" to "All", "quick" to "Quick Msg", "love" to "Love Notes", "calls" to "Calls"), mode) { mode = it }
        }

        val visible = if (mode == "love") messages.filter { m -> Chat.styles.any { it.first == m.text("style") } } else messages
        val query = search
        if (mode == "calls" && query == null) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CallHistory(space, onCall)
            }
        } else if (query != null) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(query, { search = it }, "Search messages and files")
                var filter by rememberSaveable { mutableStateOf("all") }
                Chips(listOf("all" to "All", "pinned" to "📌 Pinned", "media" to "Photos & files"), filter) { filter = it }
                Chat.search(space.items, query).asReversed()
                    .filter { filter == "all" || (filter == "pinned" && it.flag("pinned")) || (filter == "media" && it.file() != null) }
                    .take(100)
                    .forEach { found ->
                        Panel(onClick = { jumpTo(found.id) }) {
                            Text(preview(found))
                            Hint("${space.nameOf(found.slot.toLong())} · ${formatDay(messageTime(found).toLocalDate())}")
                            if (filter == "media") found.file()?.let { SharedMedia(space, it, voiceSeconds = found.long("voice")) }
                        }
                    }
            }
        } else {
            messages.firstOrNull { it.flag("pinned") && !it.deleted }?.let {
                Text(
                    "📌 ${preview(it)}", maxLines = 1,
                    modifier = Modifier.fillMaxWidth().clickable { jumpTo(it.id) }.padding(horizontal = 16.dp, vertical = 4.dp),
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
            Art(R.drawable.art_couple, Modifier.align(Alignment.BottomCenter).fillMaxWidth().aspectRatio(310f / 125f).alpha(0.22f).fadeBottom(0.75f))
            LazyColumn(Modifier.fillMaxSize().padding(horizontal = 10.dp), state = list, reverseLayout = true) {
                itemsIndexed(visible, key = { _, m -> m.id }) { index, message ->
                    val day = messageTime(message).toLocalDate()
                    val older = visible.getOrNull(index + 1)
                    Column(Modifier.fillMaxWidth()) {
                        if (older == null || messageTime(older).toLocalDate() != day) {
                            Box(Modifier.fillMaxWidth().padding(8.dp), Alignment.Center) { Hint(formatDay(day)) }
                        }
                        Bubble(
                            space, message,
                            quoted = message.text("replyTo").takeIf { it.isNotEmpty() }?.let { byId[it] },
                            reactions = reactions[message.id].orEmpty().map { it.text("emoji") },
                            status = Chat.status(message, message.id in space.state.pending, partnerReceipt),
                            onQuote = ::jumpTo,
                            onHold = { selected = message.id },
                        )
                    }
                }
            }
            if (visible.isEmpty()) Box(Modifier.fillMaxWidth().padding(24.dp).align(Alignment.Center), Alignment.Center) { Hint(if (mode == "love") "No love notes yet 💌" else "Say hello 💕") }
            }
            if (mode == "quick") Box(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) { Panel("Quick Messages ✨") { QuickMessages(space) } }
            if (mode == "love") RoyalButton(onClick = { composing = true }, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("💌 Write a love note") }
        }

        val context = replyTo ?: editing
        if (context != null) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    (if (editing != null) "Editing: " else "Replying to: ") + byId[context]?.let(::preview).orEmpty(),
                    Modifier.weight(1f), maxLines = 1, color = MaterialTheme.colorScheme.secondary,
                )
                TextButton(onClick = { replyTo = null; if (editing != null) draft = ""; editing = null }) { Text("✕") }
            }
        }

        if (mode != "calls") InputBar(
            space = space,
            draft = draft,
            onDraft = { draft = it.take(4000) },
            panel = panel,
            onPanel = { panel = if (panel == it) "" else it },
            onCompose = { composing = true },
            replyTo = replyTo,
            onSend = {
                val target = editing?.let { byId[it] }
                if (target != null) {
                    if (draft.isNotBlank()) space.save("message", patchOf("text" to draft.trim(), "edited" to true), target)
                } else {
                    space.send(draft, replyTo = replyTo)
                }
                draft = ""
                replyTo = null
                editing = null
            },
            onSent = { replyTo = null; panel = "" },
        )
    }

    byId[selected]?.let { message ->
        MessageActions(
            space, message,
            onDismiss = { selected = null },
            onReply = { replyTo = message.id; editing = null },
            onEdit = { editing = message.id; replyTo = null; draft = message.text("text") },
        )
    }
    if (composing) LoveComposer(space) { composing = false }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Bubble(
    space: Space,
    message: Item,
    quoted: Item?,
    reactions: List<String>,
    status: Chat.Status,
    onQuote: (String) -> Unit,
    onHold: () -> Unit,
) {
    val mine = message.slot == space.mySlot
    val style = message.text("style")
    val sticker = style == "sticker" && !message.deleted
    val ink = if (mine && !sticker) Color(Look.style.onMine) else Cream
    val bubble = Look.style
    val soft = ink.copy(alpha = 0.7f)
    val corner = if (Look.style.shape == ButtonShape.SQUARE) 4.dp else 20.dp
    val shape = RoundedCornerShape(topStart = corner, topEnd = corner, bottomStart = if (mine) corner else 4.dp, bottomEnd = if (mine) 4.dp else corner)
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), if (mine) Arrangement.End else Arrangement.Start, Alignment.Bottom) {
        if (!mine) { Avatar(space, message.slot, 34.dp); Box(Modifier.width(6.dp)) }
        Column(
            Modifier.widthIn(max = 280.dp)
                .then(if (sticker) Modifier else Modifier.shadow(if (Look.style.light) 2.dp else 8.dp, shape, spotColor = Pink).clip(shape)
                    .background(if (mine) Brush.linearGradient(listOf(Color(bubble.mine), Color(bubble.mineEnd))) else Brush.linearGradient(listOf(CardColour.copy(alpha = 0.97f), CardDeep.copy(alpha = 0.97f))))
                    .border(1.dp, GoldEdge, shape))
                .combinedClickable(onClick = onHold, onLongClick = onHold)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            CompositionLocalProvider(LocalContentColor provides ink) {
                if (!sticker) Text(if (mine) "${space.myName} 💕" else "${space.partnerName} 💙", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                if (message.flag("pinned")) Text("📌 Pinned", color = soft, fontSize = 11.sp)
                if (message.restored) Text("Restored from backup", color = soft, fontSize = 11.sp)
                Chat.styles.firstOrNull { it.first == style }?.let { Text(it.second, color = soft, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                if (quoted != null) {
                    Text("↪ ${preview(quoted)}", maxLines = 2, color = soft, modifier = Modifier.clickable { onQuote(quoted.id) })
                }
                if (message.deleted) {
                    Text("🚫 This message was deleted", color = soft)
                } else {
                    message.file()?.let { SharedMedia(space, it, Modifier.widthIn(max = 250.dp), message.long("voice")) }
                    val text = message.text("text")
                    if (text.isNotEmpty()) Text(text, fontSize = if (sticker) 56.sp else 16.sp, lineHeight = if (sticker) 64.sp else 22.sp)
                }
                if (reactions.isNotEmpty()) Text(reactions.joinToString(" "))
                val tick = if (!mine) "" else when (status) {
                    Chat.Status.WAITING -> "  🕓"
                    Chat.Status.SENT -> "  ✓"
                    Chat.Status.DELIVERED -> "  ✓✓"
                    Chat.Status.READ -> "  ✓✓ Read"
                }
                Text(messageTime(message).format(clock) + (if (message.flag("edited")) " · edited" else "") + tick, color = soft, fontSize = 11.sp, modifier = Modifier.align(Alignment.End))
            }
        }
    }
}

@Composable
private fun MessageActions(space: Space, message: Item, onDismiss: () -> Unit, onReply: () -> Unit, onEdit: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    var deleting by remember { mutableStateOf(false) }
    val mine = message.slot == space.mySlot
    fun act(action: () -> Unit) {
        action()
        onDismiss()
    }
    ThemedDialog(
        onDismissRequest = onDismiss,
        title = { Text(preview(message), maxLines = 2) },
        text = {
            Column {
                if (!message.deleted) {
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        Chat.reactions.forEach { emoji ->
                            TextButton(onClick = { act { space.react(message, emoji) } }) { Text(emoji, fontSize = 22.sp) }
                        }
                    }
                    TextButton(onClick = { act(onReply) }) { Text("↪ Reply") }
                    TextButton(onClick = {
                        act { space.save("message", patchOf("pinned" to !message.flag("pinned")), message) }
                    }) { Text(if (message.flag("pinned")) "📌 Unpin" else "📌 Pin") }
                    TextButton(onClick = { act { clipboard.setText(AnnotatedString(message.text("text"))) } }) { Text("📋 Copy") }
                    if (mine && message.file() == null && message.text("style") != "sticker") {
                        TextButton(onClick = { act(onEdit) }) { Text("✏️ Edit") }
                    }
                    if (mine) TextButton(onClick = { deleting = true }) { Text("🗑 Delete") }
                } else {
                    Text("This message was deleted.")
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
    if (deleting) Confirm("Delete this message for both of you?", "Delete", { deleting = false }) { act { space.delete(message) } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InputBar(
    space: Space,
    draft: String,
    onDraft: (String) -> Unit,
    panel: String,
    onPanel: (String) -> Unit,
    onCompose: () -> Unit,
    replyTo: String?,
    onSend: () -> Unit,
    onSent: () -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val recorder = remember { VoiceRecorder(context) }
    var recording by remember { mutableStateOf(false) }
    var seconds by remember { mutableStateOf(0) }
    DisposableEffect(Unit) { onDispose { recorder.stop(keep = false) } }
    LaunchedEffect(recording) {
        seconds = 0
        while (recording) {
            delay(1000)
            seconds++
        }
    }
    val pick = rememberFilePicker(space) { space.send("", file = it, replyTo = replyTo); onSent() }
    val microphone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) space.toast("Microphone permission is needed for voice messages.")
        else if (recorder.start()) recording = true
        else space.toast("Recording could not start.")
    }
    var photo by rememberSaveable { mutableStateOf<String?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        val uri = photo
        if (taken && uri != null) scope.launch { attach(context, space, Uri.parse(uri)) { space.send("", file = it) } }
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            val folder = File(context.cacheDir, "shared").apply { mkdirs() }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", File(folder, "photo-${newId()}.jpg"))
            photo = uri.toString()
            runCatching { camera.launch(uri) }.onFailure { space.toast("No camera app found.") }
        } else {
            space.toast("Camera permission is needed to take photos.")
        }
    }

    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
        if (recording) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("🔴 Recording ${seconds / 60}:${"%02d".format(seconds % 60)}", Modifier.weight(1f), color = Cream)
                TextButton(onClick = { recording = false; recorder.stop(keep = false) }) { Text("Cancel") }
                RoyalButton(onClick = {
                    recording = false
                    recorder.stop(keep = true)?.let { (file, length) ->
                        space.app.scope.launch {
                            space.send("", file = importVoice(space.app.engine, file), replyTo = replyTo, voiceSeconds = length)
                        }
                        onSent()
                    }
                }) { Text("Send") }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { onPanel("emoji") }) { Text("😊", fontSize = 22.sp) }
                OutlinedTextField(draft, onDraft, Modifier.weight(1f), placeholder = { Text("Type a message…") }, maxLines = 4)
                if (draft.isBlank()) {
                    TextButton(onClick = { microphone.launch(Manifest.permission.RECORD_AUDIO) }) { Text("🎤", fontSize = 22.sp) }
                } else {
                    RoyalButton(onClick = onSend, modifier = Modifier.padding(start = 6.dp)) { Text("Send") }
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                TextButton(onClick = onCompose) { Text("💌 Love note") }
                TextButton(onClick = { space.navigate("nudges") }) { Text("⏰ Remind") }
                TextButton(onClick = { onPanel("quick") }) { Text("✨ Quick") }
                TextButton(onClick = { pick(arrayOf("image/*", "video/*")) }) { Text("🖼 Media") }
                TextButton(onClick = { cameraPermission.launch(Manifest.permission.CAMERA) }) { Text("📷") }
                TextButton(onClick = { pick(arrayOf("*/*")) }) { Text("📎 File") }
            }
        }
        if (panel.isNotEmpty() && !recording) {
            Column(Modifier.fillMaxWidth().height(220.dp).verticalScroll(rememberScrollState())) {
                if (panel == "quick") {
                    QuickMessages(space, onSent)
                } else {
                    var tab by rememberSaveable { mutableStateOf("emoji") }
                    Chips(listOf("emoji" to "Emojis", "sticker" to "Stickers", "gif" to "GIF"), tab) { tab = it }
                    when (tab) {
                        "emoji" -> FlowRow {
                            Chat.emojis.forEach { Text(it, fontSize = 26.sp, modifier = Modifier.clickable { onDraft(draft + it) }.padding(6.dp)) }
                        }
                        "sticker" -> {
                            val addSticker = rememberFilePicker(space) { space.save("sticker", patchOf("file" to it.toJson())) }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Chat.stickers.forEach {
                                    Text(it, fontSize = 34.sp, modifier = Modifier.clickable { space.send(it, "sticker", replyTo = replyTo); onSent() }.padding(6.dp))
                                }
                                space.items.live("sticker").filterNot { it.isAvatar() }.forEach { own ->
                                    own.file()?.let { shared ->
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            SharedMedia(space, shared, Modifier.size(80.dp))
                                            Row {
                                                TextButton(onClick = { space.send("", file = shared, replyTo = replyTo); onSent() }) { Text("Send") }
                                                TextButton(onClick = { space.delete(own) }) { Text("✕") }
                                            }
                                        }
                                    }
                                }
                            }
                            TextButton(onClick = { addSticker(arrayOf("image/*")) }) { Text("➕ Make a sticker from a picture") }
                        }
                        else -> {
                            Hint("Pick a GIF saved on this phone. It plays inside the chat.")
                            RoyalButton(onClick = { pick(arrayOf("image/gif")) }) { Text("Choose a GIF") }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun QuickMessages(space: Space, onSent: () -> Unit = {}) {
    var editing by remember { mutableStateOf<Item?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Chat.quick.forEach { text ->
            AssistChip(onClick = { space.send(text); space.toast("Sent: $text"); onSent() }, label = { Text(text) })
        }
        space.items.live("quick").forEach { own ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                AssistChip(onClick = { space.send(own.text("text")); space.toast("Sent"); onSent() }, label = { Text(own.text("text")) })
                Text("✏️", Modifier.clickable { editing = own }.padding(6.dp))
            }
        }
        AssistChip(onClick = { adding = true }, label = { Text("➕ New") })
    }
    if (adding) QuickEditor(space) { adding = false }
    editing?.let { QuickEditor(space, it) { editing = null } }
}

/** The dedicated composer: pick a message type, write, send. */
@Composable
fun LoveComposer(space: Space, onDismiss: () -> Unit) {
    var style by rememberSaveable { mutableStateOf("love") }
    var text by rememberSaveable { mutableStateOf("Miss you! ❤️") }
    ThemedDialog(
        onDismissRequest = onDismiss,
        title = { Text("Send to ${space.partnerName} 💙") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Chat.styles.forEach { (value, label) ->
                    Row(Modifier.fillMaxWidth().clickable { style = value }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = style == value, onClick = { style = value })
                        Text(label)
                    }
                }
                Field(text, { text = it.take(500) }, "Your message", lines = 3)
                Hint("${text.length} / 500")
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    listOf("❤️", "😘", "🥰", "💕", "🌹", "🎁").forEach { emoji ->
                        TextButton(onClick = { text = (text + emoji).take(500) }) { Text(emoji, fontSize = 22.sp) }
                    }
                }
            }
        },
        confirmButton = {
            RoyalButton(enabled = text.isNotBlank(), onClick = {
                space.send(text, style)
                space.toast("Sent to ${space.partnerName} 💌")
                onDismiss()
            }) { Text("Send") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
