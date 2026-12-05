package com.twoverse.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.decode.VideoFrameDecoder
import coil.request.ImageRequest
import com.twoverse.app.data.sync.Item
import com.twoverse.app.domain.file
import com.twoverse.app.domain.flag
import com.twoverse.app.domain.live
import com.twoverse.app.domain.patchOf
import com.twoverse.app.domain.text
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val timelineMonth = DateTimeFormatter.ofPattern("MMMM yyyy")

private fun Item.isPicture() = file()?.mime?.let { it.startsWith("image/") || it.startsWith("video/") } == true

/** One framed keepsake: a photo, or a love-letter card for a written memory. */
@Composable
private fun Keepsake(space: Space, memory: Item, modifier: Modifier, onClick: () -> Unit) {
    val shared = memory.file()
    var picture by remember(shared?.id) { mutableStateOf<File?>(null) }
    LaunchedEffect(shared?.id, space.state.offline) {
        if (picture == null && shared != null && memory.isPicture()) {
            picture = runCatching { space.app.engine.fetch(shared.id) }.getOrNull()
        }
    }
    Box(modifier.aspectRatio(0.95f).royalGlass(18, strong = true).clickable(onClick = onClick)) {
        val image = picture
        if (image != null) {
            val request = ImageRequest.Builder(LocalContext.current).data(image)
            if (shared?.mime?.startsWith("video/") == true) request.decoderFactory(VideoFrameDecoder.Factory())
            AsyncImage(request.build(), memory.text("title"), Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Column(Modifier.fillMaxSize().padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 46.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                Text(if (memory.isPicture()) "⏳" else if (shared != null) "📄" else "💌", fontSize = 30.sp)
                Text(
                    memory.text("description").ifEmpty { memory.text("title") }, fontFamily = Script, fontSize = 20.sp,
                    color = Cream, lineHeight = 22.sp, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (memory.flag("special")) Text("💖", Modifier.align(Alignment.TopEnd).padding(8.dp), fontSize = 20.sp)
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, CardDeep.copy(alpha = 0.92f))))
                .padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
            Text(memory.text("title"), color = Cream, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(formatDay(memory.text("date")), color = Gold, fontSize = 10.sp)
        }
    }
}

@Composable
private fun Grid(space: Space, memories: List<Item>, onOpen: (Item) -> Unit) {
    memories.chunked(2).forEach { pair ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            pair.forEach { memory -> Keepsake(space, memory, Modifier.weight(1f)) { onOpen(memory) } }
            if (pair.size == 1) Box(Modifier.weight(1f))
        }
    }
}

@Composable
fun MemoriesScreen(space: Space) {
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("all") }
    var adding by rememberSaveable { mutableStateOf(false) }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<Item?>(null) }
    Title("Shared Memories 📸", "Moments we keep forever")
    Chips(listOf("all" to "All", "photos" to "Photos", "notes" to "Notes", "dates" to "Timeline", "special" to "Special 💖"), filter) { filter = it }
    Field(query, { query = it }, "Search memories")
    val all = space.items.live("memory")
        .filter { query.isBlank() || (it.text("title") + " " + it.text("description") + " " + it.text("date")).contains(query.trim(), ignoreCase = true) }
        .sortedWith(compareByDescending<Item> { it.text("date") }.thenByDescending { it.createdAt })
    val shown = when (filter) {
        "photos" -> all.filter { it.isPicture() }
        "notes" -> all.filterNot { it.isPicture() }
        "special" -> all.filter { it.flag("special") }
        else -> all
    }.take(200)
    RoyalButton(onClick = { adding = true }) { Text("➕ Add memory or note") }
    if (shown.isEmpty()) Panel { Hint("No memories here yet.") }
    if (filter == "dates") {
        shown.groupBy { runCatching { LocalDate.parse(it.text("date")).format(timelineMonth) }.getOrDefault("Undated") }
            .forEach { (month, memories) ->
                Text("✦ $month ✦", fontFamily = Script, fontSize = 26.sp, color = Gold)
                Grid(space, memories) { open = it.id }
            }
    } else {
        Grid(space, shown) { open = it.id }
    }

    space.items.live("memory").firstOrNull { it.id == open }?.let { memory ->
        ThemedDialog(
            onDismissRequest = { open = null },
            title = { Text(memory.text("title"), color = Gold) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Hint("${formatDay(memory.text("date"))} · ${space.nameOf(memory.slot.toLong())}")
                    memory.file()?.let { SharedMedia(space, it) }
                    if (memory.text("description").isNotEmpty()) Text(memory.text("description"))
                    RoyalOutlined(onClick = { space.save("memory", patchOf("special" to !memory.flag("special")), memory) }) {
                        Text(if (memory.flag("special")) "Remove from special moments" else "💖 Add to special moments")
                    }
                }
            },
            confirmButton = { TextButton(onClick = { editing = memory; open = null }) { Text("Edit or delete") } },
            dismissButton = { TextButton(onClick = { open = null }) { Text("Close") } },
        )
    }
    if (adding) MemoryEditor(space) { adding = false }
    editing?.let { MemoryEditor(space, it) { editing = null } }
}
