package com.twoverse.app.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings as SystemSettings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.twoverse.app.domain.Quiet
import com.twoverse.app.domain.RState
import com.twoverse.app.domain.Routine
import com.twoverse.app.domain.Routines
import com.twoverse.app.domain.live
import com.twoverse.app.domain.long
import com.twoverse.app.domain.newId
import com.twoverse.app.domain.patchOf
import com.twoverse.app.domain.text
import com.twoverse.app.notify.RoutineNotifications
import com.twoverse.app.notify.RoutineScheduler
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val shortClock = DateTimeFormatter.ofPattern("h:mm a")

/** What Android currently allows, with a button for each thing that would stop reminders ringing. */
@Composable
private fun RoutineHealthPanel(space: Space) {
    val context = LocalContext.current
    var health by remember { mutableStateOf(RoutineScheduler.health(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { health = RoutineScheduler.health(context) }
    if (!health.notifications) ReminderPermission(space)
    if (health.notifications && (!health.exactAlarms || health.batteryRestricted)) {
        Panel("⚡ Make sure they ring on time") {
            if (!health.exactAlarms) {
                Text("Exact alarms are off, so Android may delay reminders by several minutes.")
                RoyalButton(onClick = {
                    if (Build.VERSION.SDK_INT >= 31) context.startActivity(
                        Intent(SystemSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")),
                    )
                }) { Text("Allow exact alarms") }
            }
            if (health.batteryRestricted) {
                Text("Battery saving can pause Amoria when it is closed. Set Amoria to \"Unrestricted\" or \"Don't optimise\".")
                RoyalOutlined(onClick = {
                    context.startActivity(Intent(SystemSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                }) { Text("Open battery settings") }
            }
        }
    }
}

@Composable
private fun QuietHours(space: Space, account: String, quiet: Quiet, changed: () -> Unit) {
    var picking by remember { mutableStateOf("") }
    fun save(next: Quiet) {
        space.app.routines.setQuiet(account, next)
        RoutineScheduler.refresh(space.app)
        changed()
    }
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("🌙 Quiet hours", fontWeight = FontWeight.SemiBold)
                Hint("No reminder rings between these times.")
            }
            Switch(quiet.on, { save(quiet.copy(on = it)) })
        }
        if (quiet.on) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RoyalOutlined(onClick = { picking = "start" }, modifier = Modifier.weight(1f)) { Text("From ${Routines.clock(quiet.start)}") }
                RoyalOutlined(onClick = { picking = "end" }, modifier = Modifier.weight(1f)) { Text("Until ${Routines.clock(quiet.end)}") }
            }
        }
    }
    if (picking.isNotEmpty()) {
        ThemedTimePicker(if (picking == "start") quiet.start else quiet.end, { picking = "" }) {
            save(if (picking == "start") quiet.copy(start = it) else quiet.copy(end = it))
            picking = ""
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RoutineCard(
    space: Space, routine: Routine, state: RState, quiet: Quiet, now: Instant, account: String,
    edit: () -> Unit, changed: () -> Unit,
) {
    val app = space.app
    val zone = ZoneId.systemDefault()
    val mine = !routine.shared || routine.owner == space.mySlot
    val rings = !routine.shared || routine.to == 0 || routine.to == space.mySlot
    val today = LocalDate.now(zone)
    val next = if (rings) Routines.next(routine, state, now, zone, quiet) else null
    var deleting by remember { mutableStateOf(false) }

    val nextText = when {
        !rings -> "Rings on ${space.nameOf(routine.to.toLong())}'s phone"
        !routine.enabled -> "Switched off"
        state.paused -> "Paused"
        next == null -> "No more reminders scheduled"
        else -> {
            val at = Instant.ofEpochMilli(next.at).atZone(zone)
            "Next: ${if (at.toLocalDate() == today) "" else formatDay(at.toLocalDate()) + " "}${at.format(shortClock)}${if (next.snoozed) " (snoozed)" else ""}"
        }
    }
    val total = Routines.times(routine, today).size
    val done = Routines.doneOn(state, today, zone)
    val answers = if (routine.shared) Routines.answers(space.items, routine.id, today) else emptyList()
    val partnerDone = answers.count { it.text("state") == "done" && it.long("slot").toInt() != space.mySlot }
    val myDone = if (routine.shared) answers.count { it.text("state") == "done" && it.long("slot").toInt() == space.mySlot } else done

    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(routine.emoji, fontSize = 30.sp)
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(routine.title, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Hint(Routines.scheduleText(routine))
                Hint(nextText)
                if (rings && total > 1) Hint("Today: $myDone of $total done")
                if (routine.shared) {
                    Hint(
                        if (routine.to == 0) "💞 Shared · both of us"
                        else if (routine.owner == space.mySlot) "💌 Sent to ${space.nameOf(routine.to.toLong())}" else "💌 From ${space.nameOf(routine.owner.toLong())}",
                    )
                    if (mine && routine.to != space.mySlot && partnerDone > 0) Hint("✓ ${space.nameOf(routine.to.toLong())} answered $partnerDone today")
                    if (routine.to == 0 && partnerDone > 0) Hint("✓ ${space.partnerName} done $partnerDone today")
                } else Hint("🔒 Private to you")
            }
            if (mine) Switch(routine.enabled, {
                if (routine.shared) space.items.firstOrNull { item -> item.id == routine.id }?.let { item -> space.save("routine", patchOf("enabled" to it), item) }
                else {
                    app.routines.savePersonal(account, app.routines.personal(account).map { r -> if (r.id == routine.id) r.copy(enabled = it) else r })
                    RoutineScheduler.refresh(app)
                    changed()
                }
            })
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (mine) RoyalOutlined(onClick = edit) { Text("✏️ Edit") }
            if (rings) RoyalOutlined(onClick = {
                app.routines.update(account, routine.id) { it.copy(paused = !it.paused, snoozeAt = 0) }
                RoutineScheduler.refresh(app)
                changed()
            }) { Text(if (state.paused) "▶ Resume" else "⏸ Pause") }
            if (rings) RoyalOutlined(onClick = {
                val health = RoutineScheduler.health(app)
                if (!health.notifications) space.toast("Notifications are blocked for Amoria. Allow them first.")
                else RoutineNotifications.show(app, account, routine, System.currentTimeMillis(), state)
            }) { Text("🔔 Try it") }
            if (mine) TextButton(onClick = { deleting = true }) { Text("🗑 Delete", color = Danger) }
        }
    }
    if (deleting) {
        Confirm(if (routine.shared) "Delete \"${routine.title}\" for both of you?" else "Delete \"${routine.title}\"?", "Delete", { deleting = false }) {
            if (routine.shared) space.items.firstOrNull { it.id == routine.id }?.let(space::delete)
            else {
                app.routines.savePersonal(account, app.routines.personal(account).filter { it.id != routine.id })
                app.routines.forget(account, routine.id)
                RoutineScheduler.refresh(app)
                changed()
            }
        }
    }
}

@Composable
fun RoutinesScreen(space: Space) {
    val app = space.app
    val account = app.appearance.lastAccount
    var version by remember { mutableStateOf(0) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var startWith by remember { mutableStateOf<Routines.Preset?>(null) }
    var editing by remember { mutableStateOf<Routine?>(null) }
    var now by remember { mutableStateOf(Instant.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            now = Instant.now()
            version++
        }
    }
    val personal = remember(version, account) { app.routines.personal(account) }
    val states = remember(version, account) { app.routines.states(account) }
    val quiet = remember(version, account) { app.routines.quiet(account) }
    val shared = space.items.live("routine").map(Routines::fromItem)
    val everything = (personal + shared).sortedBy { it.title.lowercase() }

    Title("Smart Reminders 🔔", "Little nudges all day long")
    RoutineHealthPanel(space)
    RoyalButton(onClick = { adding = true }, modifier = Modifier.fillMaxWidth()) { Text("➕ New reminder") }
    QuietHours(space, account, quiet) { version++ }
    if (everything.isEmpty()) {
        Panel("Start with a favourite") {
            Hint("Tap one to set it up in seconds.")
            Chips(Routines.presets.map { it.title to "${it.emoji} ${it.title}" }, "") { title ->
                startWith = Routines.presets.firstOrNull { it.title == title }
                adding = true
            }
        }
    }
    everything.forEach { routine ->
        androidx.compose.runtime.key(routine.id) {
            RoutineCard(space, routine, states[routine.id] ?: RState(), quiet, now, account, { editing = routine }) { version++ }
        }
    }
    if (adding) RoutineEditor(space, null, { adding = false; startWith = null }, startWith) { version++ }
    editing?.let { RoutineEditor(space, it, { editing = null }) { version++ } }
}

@Composable
fun RoutineEditor(space: Space, existing: Routine?, onDismiss: () -> Unit, start: Routines.Preset? = null, saved: () -> Unit) {
    val app = space.app
    var preset by remember { mutableStateOf(start) }
    var emoji by remember { mutableStateOf(existing?.emoji ?: start?.emoji ?: "💧") }
    var days by remember { mutableStateOf(existing?.days?.map { it.toString() }?.toSet() ?: emptySet()) }
    val base = preset
    val partner = space.snapshot.partner?.slot ?: 0
    val everyOptions = Routines.intervals.map { it.first.toString() to it.second } + listOf("1440" to "Once a day", "custom" to "Custom")
    val everyNow = existing?.every ?: base?.every ?: 60
    val everyInitial = everyOptions.firstOrNull { it.first == everyNow.toString() }?.first ?: "custom"

    androidx.compose.runtime.key(base) {
        FormDialog(
            title = if (existing == null) "New reminder 🔔" else "Edit reminder",
            fields = listOfNotNull(
                FormField("title", "Name (e.g. Drink Water)", initial = existing?.title ?: base?.title.orEmpty()),
                FormField("description", "Short note (optional)", initial = existing?.description.orEmpty()),
                FormField("message", "My own message (leave empty for surprise messages)", Type.LONG_TEXT, existing?.message.orEmpty()),
                FormField("style", "Message style", Type.CHOICE, existing?.style ?: "funny", Routines.styles),
                FormField("every", "Repeat every", Type.CHOICE, everyInitial, everyOptions),
                FormField("customEvery", "Custom minutes (5 or more)", initial = if (everyInitial == "custom") everyNow.toString() else ""),
                FormField("start", "Start", Type.TIME, existing?.start ?: base?.start ?: "08:00"),
                FormField("end", "End", Type.TIME, existing?.end ?: base?.end ?: "22:00"),
                FormField("first", "First notification (optional)", Type.TIME, existing?.first.orEmpty()),
                FormField("repeat", "Which days", Type.CHOICE, existing?.repeat ?: "daily", Routines.repeats),
                FormField("dates", "Custom dates (2026-12-31, 2027-01-05)", initial = existing?.dates?.joinToString(", ").orEmpty()),
                if (existing == null) FormField(
                    "who", "Who gets it", Type.CHOICE, "me",
                    listOf("me" to "🔒 Just me", "partner" to "💌 ${space.partnerName}", "both" to "💞 Both of us"),
                ) else null,
                FormField("enabled", "Switched on", Type.SWITCH, (existing?.enabled ?: true).toString()),
            ),
            onDismiss = onDismiss,
            extra = {
                if (existing == null) {
                    Hint("Quick start")
                    Chips(Routines.presets.map { it.title to "${it.emoji} ${it.title}" }, base?.title.orEmpty()) { title ->
                        Routines.presets.firstOrNull { it.title == title }?.let { preset = it; emoji = it.emoji }
                    }
                }
                Hint("Icon")
                Chips(Routines.emojis.map { it to it }, emoji) { emoji = it }
                Hint("Chosen days (when \"Which days\" is Chosen days)")
                Chips((1..7).map { "$it" to (if ("$it" in days) "✓ ${Routines.dayName(it)}" else Routines.dayName(it)) }, "") { d ->
                    days = if (d in days) days - d else days + d
                }
                if (existing != null) Hint(if (existing.shared) "Shared reminders keep their recipient." else "🔒 Private to you.")
                Hint("Rings follow your phone's clock and time zone.")
            },
        ) { v ->
            val every = if (v.getValue("every") == "custom") v.getValue("customEvery").trim().toIntOrNull() ?: 0 else v.getValue("every").toIntOrNull() ?: 0
            val who = v["who"] ?: if (existing?.shared == true) "shared" else "me"
            val shared = who != "me" && !(existing != null && !existing.shared)
            val routine = Routine(
                id = existing?.id ?: newId(),
                title = v.getValue("title").trim().take(60),
                emoji = emoji,
                description = v.getValue("description").trim().take(80),
                message = v.getValue("message").trim().take(200),
                style = v.getValue("style"),
                every = every,
                start = v.getValue("start"),
                end = v.getValue("end"),
                first = v.getValue("first"),
                repeat = v.getValue("repeat"),
                days = days.mapNotNull { it.toIntOrNull() }.sorted(),
                dates = v.getValue("dates").split(',', ' ', '\n', ';').map { it.trim() }.filter { it.isNotEmpty() },
                tz = ZoneId.systemDefault().id,
                enabled = v["enabled"] == "true",
                to = when (who) { "partner" -> partner; "shared" -> existing?.to ?: 0; else -> 0 },
                owner = existing?.owner ?: space.mySlot,
                shared = shared,
                createdAt = existing?.createdAt?.takeIf { it > 0 } ?: System.currentTimeMillis(),
            )
            Routines.problem(routine)?.let { return@FormDialog it }
            val account = app.appearance.lastAccount
            if (existing == null && app.routines.personal(account).size + space.items.live("routine").size >= Routines.MAX_ROUTINES) {
                return@FormDialog "That is a lot of reminders already. Delete one you no longer need first."
            }
            if (routine.shared) {
                val item = existing?.let { e -> space.items.firstOrNull { it.id == e.id } }
                space.save("routine", Routines.toPatch(routine), item, id = routine.id)
            } else {
                app.routines.savePersonal(account, app.routines.personal(account).filter { it.id != routine.id } + routine)
                // A saved change starts from now: nothing older is counted as missed, and old snoozes and skips are dropped.
                app.routines.update(account, routine.id) { it.copy(lastFired = System.currentTimeMillis(), snoozeAt = 0, skipped = emptyList()) }
                RoutineScheduler.refresh(app)
            }
            saved()
            space.toast("Reminder saved.")
            null
        }
    }
}
