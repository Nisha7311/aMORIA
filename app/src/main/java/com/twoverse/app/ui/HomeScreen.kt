package com.twoverse.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.twoverse.app.R
import com.twoverse.app.data.Snapshot
import com.twoverse.app.domain.Chat
import com.twoverse.app.domain.Money
import com.twoverse.app.domain.Plans
import com.twoverse.app.domain.file
import com.twoverse.app.domain.live
import com.twoverse.app.domain.text
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private val todayFormat = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy")

@Composable
fun HomeScreen(space: Space) {
    val today = LocalDate.now()
    val items = space.items

    Row(Modifier.fillMaxWidth(), Arrangement.End) {
        Text("🔔", Modifier.clickable { space.navigate("reminders") }.padding(8.dp), fontSize = 22.sp)
        Text("⚙️", Modifier.clickable { space.navigate("more") }.padding(8.dp), fontSize = 22.sp)
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("👑", fontSize = 24.sp)
        Text(
            space.snapshot.couple?.name.orEmpty(),
            fontFamily = Script, fontWeight = FontWeight.Bold, fontSize = 50.sp, lineHeight = 54.sp, textAlign = TextAlign.Center,
            style = TextStyle(color = Gold, shadow = Shadow(Pink, blurRadius = 26f)),
        )
        Text("${space.myName} ♡ ${space.partnerName}", color = Cream, fontSize = 15.sp)
    }
    Banner(R.drawable.art_couple, 310f / 125f)
    GamesCard(space)

    val unread = Chat.unread(items, space.state.coupleId, space.mySlot)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Tile("💬", "Chat", Modifier.weight(1f), unread) { space.navigate("chat") }
        Tile("💰", "Money", Modifier.weight(1f)) { space.navigate("money") }
        Tile("💌", "Plans", Modifier.weight(1f)) { space.navigate("plans") }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Tile("🖼️", "Memories", Modifier.weight(1f)) { space.navigate("memories") }
        Tile("✅", "Tasks", Modifier.weight(1f)) { space.navigate("tasks") }
        Tile("🎯", "Goals", Modifier.weight(1f)) { space.navigate("goals") }
    }

    Panel {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text("📅 Today", fontFamily = Script, fontSize = 26.sp, color = Gold)
            Hint(today.format(todayFormat))
        }
        val now = LocalDateTime.now()
        val due = Plans.openTasks(items).filter { it.text("date") == today.toString() || Plans.isOverdue(it, now) }
        val events = items.live("event").filter { Plans.occursOn(it, today) }
        if (due.isEmpty() && events.isEmpty()) Hint("A free, peaceful day in the kingdom.")
        events.forEach { EventRow(space, it, today) { space.navigate("events") } }
        due.take(4).forEach { TaskRow(space, it) { space.navigate("tasks") } }
        if (due.size > 4) Hint("and ${due.size - 4} more")
    }

    TodayNudges(space)
    RecurringStatus(space, YearMonth.now(), actions = true) { space.navigate("money") }

    val upcoming = Plans.upcoming(items, today).filter { it.second.isAfter(today) }.take(3)
    Panel("Upcoming", onClick = { space.navigate("events") }) {
        if (upcoming.isEmpty()) Hint("Nothing planned yet.")
        upcoming.forEach { (event, date) -> EventRow(space, event, date) { space.navigate("events") } }
    }

    val summary = Money.summary(Money.month(items, YearMonth.now()))
    Panel("Royal treasury", onClick = { space.navigate("money") }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(Money.format(summary.balance, space.currency), color = Cream, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Hint("↑ ${Money.format(summary.income, space.currency)}   ↓ ${Money.format(summary.expense, space.currency)} this month")
            }
            GoldCoins(Modifier.size(84.dp, 54.dp))
        }
    }

    val last = Chat.messages(items).lastOrNull { !it.deleted }
    if (last != null) {
        Panel("Latest whisper", onClick = { space.navigate("chat") }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Avatar(space, last.slot, 38.dp)
                Text(last.text("text").ifEmpty { "📎 ${last.file()?.name.orEmpty()}" }, maxLines = 2)
            }
        }
    }

    items.live("goal").filter { Plans.percent(items, it) < 100 }.take(2).forEach { GoalCard(space, it) { space.navigate("goals") } }

    val memories = items.live("memory").sortedByDescending { it.text("date") }
    Panel("Memories", onClick = { space.navigate("memories") }) {
        if (memories.isEmpty()) Hint("Add your first memory.")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            memories.take(4).forEach { memory ->
                memory.file()?.let { SharedMedia(space, it, Modifier.width(120.dp)) } ?: Text("📝 ${memory.text("title")}")
            }
        }
    }

    History(space.snapshot, limit = 3)
}

@Composable
fun History(snapshot: Snapshot, limit: Int) {
    var all by rememberSaveable { mutableStateOf(false) }
    Panel("Our story so far") {
        snapshot.activity.take(if (all) 200 else limit).forEach {
            Text("${it.actorName ?: "Someone"}: ${it.summary}")
            Hint(formatTime(it.createdAt) + if (it.restored) " · restored from backup" else "")
        }
        if (snapshot.activity.size > limit) TextButton(onClick = { all = !all }) { Text(if (all) "Show less" else "Show all") }
    }
}

private val quickActions = listOf(
    Triple("expense", "💸", "Expense"), Triple("income", "💰", "Income"),
    Triple("reminder", "🔔", "Reminder"), Triple("task", "✅", "Task"),
    Triple("event", "📅", "Event"), Triple("love", "💌", "Love note"),
    Triple("memory", "📸", "Memory"), Triple("goal", "🎯", "Goal"),
    Triple("nudge", "⏰", "Love reminder"), Triple("bill", "🔁", "Recurring bill"),
    Triple("quick", "✨", "Quick message"),
)

/** Fades and lifts each action in, one after another. */
@Composable
private fun MagicAction(index: Int, icon: String, label: String, modifier: Modifier, onClick: () -> Unit) {
    val appear = remember { Animatable(if (Look.animations) 0f else 1f) }
    LaunchedEffect(Unit) {
        delay(index * 45L)
        appear.animateTo(1f, tween(320))
    }
    Row(
        modifier.graphicsLayer { alpha = appear.value; translationY = (1f - appear.value) * 40f }
            .royalGlass(18, strong = true).clickable(onClick = onClick).height(66.dp).padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(icon, fontSize = 26.sp)
        Text("  $label", color = Cream, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
    }
}

@Composable
fun QuickAddScreen(space: Space) {
    var open by rememberSaveable { mutableStateOf("") }
    Title("Quick Add ➕", "One tap, one short form.")
    quickActions.dropLast(1).chunked(2).forEachIndexed { row, pair ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            pair.forEachIndexed { column, (key, icon, label) ->
                MagicAction(row * 2 + column, icon, label, Modifier.weight(1f)) { open = key }
            }
        }
    }
    val (key, icon, label) = quickActions.last()
    MagicAction(10, icon, label, Modifier.fillMaxWidth(0.72f)) { open = key }
    Box(Modifier.fillMaxWidth(0.85f)) { Banner(R.drawable.art_book, 162f / 54f) }

    val close = { open = "" }
    when (open) {
        "expense", "income" -> TxnEditor(space, open, onDismiss = close)
        "reminder" -> TaskEditor(space, reminder = true, onDismiss = close)
        "task" -> TaskEditor(space, reminder = false, onDismiss = close)
        "event" -> EventEditor(space, onDismiss = close)
        "love" -> LoveComposer(space, close)
        "memory" -> MemoryEditor(space, onDismiss = close)
        "goal" -> GoalEditor(space, onDismiss = close)
        "nudge" -> NudgeEditor(space, onDismiss = close)
        "bill" -> BillEditor(space, onDismiss = close)
        "quick" -> ThemedDialog(
            onDismissRequest = close,
            title = { Text("Quick messages ✨") },
            text = { Column { QuickMessages(space, close) } },
            confirmButton = { TextButton(onClick = close) { Text("Close") } },
        )
    }
}
