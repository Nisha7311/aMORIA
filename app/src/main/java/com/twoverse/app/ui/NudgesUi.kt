package com.twoverse.app.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings as SystemSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.twoverse.app.data.sync.Item
import com.twoverse.app.domain.Nudges
import com.twoverse.app.domain.date
import com.twoverse.app.domain.flag
import com.twoverse.app.domain.live
import com.twoverse.app.domain.long
import com.twoverse.app.domain.patchOf
import com.twoverse.app.domain.text
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val clockText = DateTimeFormatter.ofPattern("h:mm a")
private val weekdayNames = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

/** A warning with a fix when the phone is not allowing reminders to appear. */
@Composable
fun ReminderPermission(space: Space) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { allowed = NotificationManagerCompat.from(context).areNotificationsEnabled() }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        allowed = granted
        if (!granted) context.startActivity(
            Intent(SystemSettings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(SystemSettings.EXTRA_APP_PACKAGE, context.packageName),
        )
    }
    if (!allowed || !space.app.settings.enabled("reminder")) {
        Panel("🔕 Reminders cannot appear on this phone") {
            Text(if (!allowed) "Notifications are not allowed for Amoria." else "Reminder notifications are switched off under More.")
            RoyalButton(onClick = {
                if (!allowed && Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
                else if (!allowed) context.startActivity(
                    Intent(SystemSettings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(SystemSettings.EXTRA_APP_PACKAGE, context.packageName),
                )
                else { space.app.settings.setEnabled("reminder", true); space.navigate("nudges") }
            }) { Text("Allow reminders") }
        }
    }
}

@Composable
fun NudgeEditor(space: Space, existing: Item? = null, onDismiss: () -> Unit) {
    var template by remember { mutableStateOf<Nudges.Template?>(null) }
    var browsing by remember { mutableStateOf(false) }
    var days by remember { mutableStateOf(existing?.text("days").orEmpty().split(',').filter { it.isNotEmpty() }.toSet()) }
    val partner = space.snapshot.partner?.slot ?: 0
    val start = template
    key(start) {
        FormDialog(
            title = if (existing == null) "New reminder 💌" else "Edit reminder",
            fields = listOf(
                FormField("message", "Message", initial = start?.message ?: existing?.text("message").orEmpty()),
                FormField("emoji", "Emoji", initial = start?.emoji ?: existing?.text("emoji")?.ifEmpty { "❤️" } ?: "❤️"),
                FormField("category", "Category", Type.CHOICE, start?.category ?: existing?.text("category")?.ifEmpty { Nudges.categories[1] } ?: Nudges.categories[1],
                    Nudges.categories.map { it to it }),
                FormField("to", "Send to", Type.CHOICE, existing?.long("to")?.toString() ?: "$partner",
                    listOf("$partner" to space.partnerName, "${space.mySlot}" to "Me", "0" to "Both")),
                FormField("date", "Starts on", Type.DATE, existing?.text("date") ?: LocalDate.now().toString()),
                FormField("time", "Exact time", Type.TIME, start?.time ?: existing?.text("time") ?: "09:00"),
                FormField("repeat", "Repeat", Type.CHOICE, start?.repeat ?: existing?.text("repeat")?.ifEmpty { "once" } ?: "daily", Nudges.repeats),
                FormField("every", "Every how many days (for \"every few days\")", initial = existing?.long("every")?.takeIf { it > 0 }?.toString() ?: "2"),
                FormField("enabled", "Switched on", Type.SWITCH, (existing?.let(Nudges::enabled) ?: true).toString()),
            ),
            onDismiss = onDismiss,
            onDelete = existing?.let { { space.delete(it) } },
            extra = {
                if (existing == null) RoyalOutlined(onClick = { browsing = true }) { Text("📚 Choose from ${Nudges.templates.size} templates") }
                Hint("Chosen days (used when Repeat is \"Chosen days\")")
                Chips(weekdayNames.mapIndexed { i, n -> "${i + 1}" to (if ("${i + 1}" in days) "✓ $n" else n) }, "") { d ->
                    days = if (d in days) days - d else days + d
                }
            },
        ) { v ->
            val message = v.getValue("message").trim()
            if (message.isEmpty()) return@FormDialog "Write a message."
            if (v.getValue("date").isEmpty() || v.getValue("time").isEmpty()) return@FormDialog "Choose a date and time."
            val repeat = v.getValue("repeat")
            if (repeat == "days" && days.isEmpty()) return@FormDialog "Pick at least one day."
            val every = v.getValue("every").trim().toIntOrNull() ?: 1
            if (repeat == "interval" && every !in 1..365) return@FormDialog "Choose 1 to 365 days."
            if (repeat == "once" && java.time.LocalDateTime.of(LocalDate.parse(v.getValue("date")), java.time.LocalTime.parse(v.getValue("time"))).isBefore(java.time.LocalDateTime.now())) {
                return@FormDialog "That time has already passed."
            }
            space.save(
                "nudge",
                patchOf(
                    "message" to message.take(160), "emoji" to v.getValue("emoji").trim().take(8), "category" to v["category"],
                    "to" to v.getValue("to").toInt(), "date" to v["date"], "time" to v["time"], "repeat" to repeat,
                    "days" to days.sorted().joinToString(","), "every" to every, "enabled" to (v["enabled"] == "true"),
                    "tz" to ZoneId.systemDefault().id,
                ),
                existing,
            )
            space.toast("Reminder saved.")
            null
        }
    }
    if (browsing) TemplatePicker(onDismiss = { browsing = false }) { template = it; browsing = false }
}

@Composable
private fun key(value: Any?, content: @Composable () -> Unit) = androidx.compose.runtime.key(value) { content() }

@Composable
private fun TemplatePicker(onDismiss: () -> Unit, onPick: (Nudges.Template) -> Unit) {
    var category by remember { mutableStateOf(Nudges.categories[1]) }
    ThemedDialog(
        onDismissRequest = onDismiss,
        title = { Text("Templates") },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                Chips(Nudges.categories.map { it to it }, category) { category = it }
                Nudges.templates.filter { it.category == category }.forEach {
                    Text("${it.emoji}  ${it.message}", Modifier.fillMaxWidth().clickable { onPick(it) }.padding(vertical = 10.dp))
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OccurrenceCard(space: Space, o: Nudges.Occurrence) {
    val sender = o.nudge.slot
    val mine = o.slot == space.mySlot
    var snoozing by remember { mutableStateOf(false) }
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(space, sender, 40.dp)
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text("${o.nudge.text("emoji")} ${o.nudge.text("message")}", fontWeight = FontWeight.SemiBold)
                Hint("From ${space.nameOf(sender.toLong())} to ${space.nameOf(o.slot.toLong())} · ${o.nudge.text("category")}")
                Hint("${formatDay(o.at.toLocalDate())} at ${o.at.withZoneSameInstant(ZoneId.systemDefault()).format(clockText)}")
            }
            Pill(
                if (!mine && o.state == Nudges.State.DUE && o.delivered) "Delivered" else o.state.label,
                when (o.state) {
                    Nudges.State.DONE -> Success
                    Nudges.State.MISSED -> Danger
                    else -> Pink
                },
            )
        }
        if (mine && o.state != Nudges.State.DONE && o.state != Nudges.State.UPCOMING && o.state != Nudges.State.OFF) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                RoyalButton(onClick = { space.run(Nudges.done(space.items, o.nudge.id, o.day, o.slot, System.currentTimeMillis())) }) { Text("✓ Done") }
                RoyalOutlined(onClick = { snoozing = !snoozing }) { Text("⏰ Snooze") }
                RoyalOutlined(onClick = { space.navigate("chat") }) { Text("💬 Reply") }
            }
            if (snoozing) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(5, 10, 30).forEach { minutes ->
                        TextButton(onClick = {
                            space.run(Nudges.snooze(space.items, o.nudge.id, o.day, o.slot, minutes, System.currentTimeMillis()))
                            snoozing = false
                        }) { Text("$minutes min") }
                    }
                }
            }
        }
    }
}

/** Today's reminders for me, for the Home screen. */
@Composable
fun TodayNudges(space: Space) {
    val today = LocalDate.now()
    val mine = Nudges.between(space.items, today, today, Instant.now()).filter { it.slot == space.mySlot && it.state != Nudges.State.DONE }
    Panel("Love & care today 💌", onClick = { space.navigate("nudges") }) {
        if (mine.isEmpty()) Hint("Nothing waiting. Send your partner a little reminder.")
        mine.take(3).forEach {
            Text("${it.nudge.text("emoji")} ${it.nudge.text("message")}")
            Hint("${it.at.withZoneSameInstant(ZoneId.systemDefault()).format(clockText)} · ${space.nameOf(it.nudge.slot.toLong())} · ${it.state.label}")
        }
    }
}

@Composable
fun NudgesScreen(space: Space) {
    var view by rememberSaveable { mutableStateOf("today") }
    var category by rememberSaveable { mutableStateOf("All") }
    var query by rememberSaveable { mutableStateOf("") }
    var adding by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Item?>(null) }
    var now by remember { mutableStateOf(Instant.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            now = Instant.now()
        }
    }
    val today = LocalDate.now()
    Title("Love & Care ⏰", "Little reminders for each other")
    ReminderPermission(space)
    RoyalButton(onClick = { adding = true }) { Text("➕ New reminder") }
    Chips(
        listOf("today" to "Today", "upcoming" to "Upcoming", "done" to "Completed", "missed" to "Missed", "sent" to "Sent", "received" to "Received", "recurring" to "Recurring"),
        view,
    ) { view = it }
    Chips((listOf("All") + Nudges.categories).map { it to it }, category) { category = it }
    Field(query, { query = it }, "Search reminders")
    fun matches(nudge: Item) = (category == "All" || nudge.text("category") == category) &&
        (query.isBlank() || nudge.text("message").contains(query.trim(), true))

    if (view == "recurring" || view == "sent") {
        val mine = space.items.live("nudge").filter(::matches)
            .filter { if (view == "recurring") it.text("repeat") != "once" && Nudges.enabled(it) else it.slot == space.mySlot }
            .sortedBy { it.text("time") }
        if (mine.isEmpty()) Panel { Hint("Nothing here yet.") }
        mine.forEach { nudge ->
            val own = nudge.slot == space.mySlot
            Panel(onClick = if (own) ({ editing = nudge }) else null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${nudge.text("emoji")} ${nudge.text("message")}", fontWeight = FontWeight.SemiBold)
                        Hint(
                            "${Nudges.repeats.firstOrNull { it.first == nudge.text("repeat") }?.second} at ${nudge.text("time")} · from ${space.nameOf(nudge.slot.toLong())} to ${space.nameOf(nudge.long("to"))}" +
                                if (own) " · tap to edit" else "",
                        )
                        if (view == "sent") {
                            Nudges.between(space.items, today.minusDays(7), today, now).lastOrNull { it.nudge.id == nudge.id && !it.at.toInstant().isAfter(now) }
                                ?.let { Hint("Last: ${formatDay(it.day)} · ${if (it.delivered && it.state != Nudges.State.DONE) "Delivered" else it.state.label}") }
                        }
                    }
                    if (own) Switch(Nudges.enabled(nudge), { space.save("nudge", patchOf("enabled" to it), nudge) })
                }
            }
        }
    } else {
        val found = when (view) {
            "upcoming" -> Nudges.between(space.items, today, today.plusDays(7), now).filter { it.state == Nudges.State.UPCOMING || it.state == Nudges.State.SNOOZED }
            "done" -> Nudges.between(space.items, today.minusDays(30), today, now).filter { it.state == Nudges.State.DONE }.asReversed()
            "missed" -> Nudges.between(space.items, today.minusDays(14), today, now).filter { it.state == Nudges.State.MISSED }.asReversed()
            "received" -> Nudges.between(space.items, today.minusDays(7), today, now).filter { it.slot == space.mySlot && it.nudge.slot != space.mySlot && !it.at.toInstant().isAfter(now) }.asReversed()
            else -> Nudges.between(space.items, today, today, now)
        }.filter { matches(it.nudge) }
        if (found.isEmpty()) Panel { Hint("Nothing here.") }
        found.take(80).forEach { OccurrenceCard(space, it) }
    }
    if (adding) NudgeEditor(space) { adding = false }
    editing?.let { NudgeEditor(space, it) { editing = null } }
}
