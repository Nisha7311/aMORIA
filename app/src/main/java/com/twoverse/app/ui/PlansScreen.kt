package com.twoverse.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.twoverse.app.R
import com.twoverse.app.data.sync.Item
import com.twoverse.app.domain.Money
import com.twoverse.app.domain.Plans
import com.twoverse.app.domain.file
import com.twoverse.app.domain.flag
import com.twoverse.app.domain.live
import com.twoverse.app.domain.long
import com.twoverse.app.domain.patchOf
import com.twoverse.app.domain.text
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

private val monthName = DateTimeFormatter.ofPattern("MMMM yyyy")
private val dateName = DateTimeFormatter.ofPattern("MMM d, yyyy")

val planRoutes = listOf("plans", "tasks", "reminders", "goals", "events", "trips", "nudges")

private fun parseDay(value: String): LocalDate? = runCatching { LocalDate.parse(value) }.getOrNull()
private fun shortDate(value: String) = parseDay(value)?.format(dateName).orEmpty()

fun daysLeft(date: LocalDate, today: LocalDate = LocalDate.now()): String {
    val days = ChronoUnit.DAYS.between(today, date)
    return when {
        days == 0L -> "Today 🎉"
        days == 1L -> "Tomorrow"
        days > 1 -> "$days days left"
        else -> "${-days} days ago"
    }
}

@Composable
fun Pill(text: String, color: Color = Pink) {
    Text(
        text,
        Modifier.royalGlass(20).padding(horizontal = 10.dp, vertical = 4.dp),
        color = color, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
    )
}

@Composable
fun PlansScreen(space: Space, section: String) {
    when (section) {
        "tasks", "reminders" -> Title("Tasks & Reminders ✅")
        "goals" -> Title("Goals 🎯")
        "events" -> Title("Events 🎊", "Every day worth celebrating")
        "trips" -> Title("Our Journeys ✈️")
        "nudges" -> Unit
        else -> Title("Plans 📅")
    }
    Chips(
        listOf("plans" to "Calendar", "tasks" to "Tasks", "reminders" to "Reminders", "nudges" to "Love & Care", "goals" to "Goals", "events" to "Events", "trips" to "Trips"),
        section,
    ) { space.navigate(it) }
    when (section) {
        "tasks" -> Tasks(space, reminders = false)
        "reminders" -> Tasks(space, reminders = true)
        "goals" -> Goals(space)
        "events" -> Events(space)
        "trips" -> Trips(space)
        "nudges" -> NudgesScreen(space)
        else -> Calendar(space)
    }
}

// ------------------------------------------------------------------ calendar

@Composable
private fun Calendar(space: Space) {
    val today = LocalDate.now()
    var dayText by rememberSaveable { mutableStateOf(today.toString()) }
    val day = LocalDate.parse(dayText)
    val month = YearMonth.from(day)
    var adding by rememberSaveable { mutableStateOf("") }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var task by remember { mutableStateOf<Item?>(null) }
    val events = space.items.live("event")

    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        RoyalButton(onClick = { adding = "event" }) { Text("➕ Event") }
        RoyalOutlined(onClick = { adding = "trip" }) { Text("✈️ Plan a trip") }
    }
    Column(Modifier.fillMaxWidth().royalGlass(26, strong = true).padding(10.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            TextButton(onClick = { dayText = day.minusMonths(1).toString() }) { Text("‹", fontSize = 26.sp, color = Gold) }
            Text(month.format(monthName), color = Cream, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            TextButton(onClick = { dayText = day.plusMonths(1).toString() }) { Text("›", fontSize = 26.sp, color = Gold) }
        }
        Ornament(Modifier.align(Alignment.CenterHorizontally))
        Row(Modifier.padding(vertical = 4.dp)) {
            listOf("M", "T", "W", "T", "F", "S", "S").forEach { Text(it, Modifier.weight(1f), color = Gold, textAlign = TextAlign.Center, fontWeight = FontWeight.Bold) }
        }
        val lead = month.atDay(1).dayOfWeek.value - 1
        (0 until 6).forEach { week ->
            val first = week * 7 - lead + 1
            if (first <= month.lengthOfMonth()) {
                Row {
                    (0 until 7).forEach { column ->
                        val number = first + column
                        if (number !in 1..month.lengthOfMonth()) {
                            Box(Modifier.weight(1f))
                        } else {
                            val date = month.atDay(number)
                            val busy = events.any { Plans.occursOn(it, date) }
                            val due = space.items.live("task").any { !it.flag("done") && it.text("date") == date.toString() }
                            Box(Modifier.weight(1f).height(44.dp).clickable { dayText = date.toString() }, Alignment.Center) {
                                if (date == day) {
                                    val edge = Gold
                                    Canvas(Modifier.size(40.dp)) {
                                        glow(center, size.width * 0.7f, Pink.copy(alpha = 0.7f))
                                        val heart = heartPath(Offset(center.x, center.y + 2 * density), size.width * 0.33f)
                                        drawPath(heart, Pink.copy(alpha = 0.55f))
                                        drawPath(heart, edge, style = Stroke(1.8f * density))
                                    }
                                }
                                Text("$number", color = if (date == today) Gold else Cream, fontWeight = if (date == today || date == day) FontWeight.Bold else FontWeight.Normal)
                                if (busy || due) Text(if (busy) "♥" else "•", Modifier.align(Alignment.BottomCenter), color = if (busy) Pink else Gold, fontSize = 9.sp)
                            }
                        }
                    }
                }
            }
        }
    }
    Panel(formatDay(day)) {
        val onDay = events.filter { Plans.occursOn(it, day) }
        val tasks = space.items.live("task").filter { it.text("date") == dayText }
        if (onDay.isEmpty() && tasks.isEmpty()) Hint("Nothing planned.")
        onDay.forEach { EventRow(space, it, day) { open = it.id } }
        tasks.forEach { item -> TaskRow(space, item) { task = item } }
    }
    Panel("Upcoming") {
        val upcoming = Plans.upcoming(space.items, today).take(5)
        if (upcoming.isEmpty()) Hint("Nothing planned yet.")
        upcoming.forEach { (event, date) -> EventRow(space, event, date) { open = event.id } }
    }

    if (adding == "event") EventEditor(space, day = day) { adding = "" }
    if (adding == "trip") TripEditor(space, day = day) { adding = "" }
    task?.let { TaskEditor(space, false, it) { task = null } }
    events.firstOrNull { it.id == open }?.let { EventDetail(space, it) { open = null } }
}

private fun eventIcon(event: Item) =
    eventTypes.firstOrNull { it.first == event.text("type") }?.second?.substringBefore(' ') ?: "📅"

@Composable
fun EventRow(space: Space, event: Item, date: LocalDate?, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(eventIcon(event), fontSize = 24.sp)
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Text(event.text("title") + if (event.flag("done")) " ✓" else "", fontWeight = FontWeight.SemiBold)
            Hint(listOf(date?.format(dateName).orEmpty(), event.text("time"), event.text("location")).filter { it.isNotEmpty() }.joinToString(" · "))
        }
        if (date != null && !event.flag("done")) Pill(daysLeft(date))
    }
}

// ------------------------------------------------------------------ events

@Composable
private fun Countdown(event: Item, date: LocalDate) {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(event.id) {
        while (true) {
            now = LocalDateTime.now()
            delay(1000)
        }
    }
    val left = Duration.between(now, Plans.startOf(event, date))
    Column(Modifier.fillMaxWidth().royalGlass(26, strong = true).padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("🎆 Next celebration", color = Gold, fontSize = 13.sp)
        Text("${eventIcon(event)} ${event.text("title")}", fontFamily = Script, fontSize = 30.sp, color = Cream, textAlign = TextAlign.Center)
        if (left.isNegative) {
            Text("It's happening! 🥳", color = Pink, fontSize = 20.sp)
        } else {
            val parts = listOf(left.toDays() to "days", left.toHours() % 24 to "hours", left.toMinutes() % 60 to "min", left.seconds % 60 to "sec")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                parts.forEach { (value, unit) ->
                    Column(Modifier.royalGlass(14).padding(horizontal = 12.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("$value", color = Cream, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Text(unit, color = Gold, fontSize = 10.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun Events(space: Space) {
    val today = LocalDate.now()
    var filter by rememberSaveable { mutableStateOf("upcoming") }
    var adding by rememberSaveable { mutableStateOf("") }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val upcoming = Plans.upcoming(space.items, today)
    Chips(listOf("all" to "All", "upcoming" to "Upcoming", "special" to "Anniversaries & birthdays", "past" to "Past"), filter) { filter = it }
    upcoming.firstOrNull()?.let { (event, date) -> if (filter != "past") Countdown(event, date) }
    val past = Plans.completed(space.items, today).map { it to parseDay(it.text("date")) }
    val listed: List<Pair<Item, LocalDate?>> = when (filter) {
        "past" -> past
        "special" -> upcoming.filter { it.first.text("type") in listOf("anniversary", "birthday", "important") }
        "all" -> upcoming + past
        else -> upcoming
    }
    if (listed.isEmpty()) Panel { Hint("No events here yet.") }
    listed.take(100).forEach { (event, date) -> Panel(onClick = { open = event.id }) { EventRow(space, event, date) { open = event.id } } }
    RoyalButton(onClick = { adding = "event" }) { Text("➕ Add event") }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        RoyalOutlined(onClick = { adding = "anniversary" }) { Text("💍 Anniversary") }
        RoyalOutlined(onClick = { adding = "birthday" }) { Text("🎂 Birthday") }
    }
    if (adding.isNotEmpty()) EventEditor(space, type = adding) { adding = "" }
    space.items.live("event").firstOrNull { it.id == open }?.let { EventDetail(space, it) { open = null } }
}

/** Details, completion and (for trips) packing checklist, spending and memories. */
@Composable
private fun EventDetail(space: Space, event: Item, onDismiss: () -> Unit) {
    var editing by rememberSaveable { mutableStateOf(false) }
    var remembering by rememberSaveable { mutableStateOf(false) }
    val trip = event.text("type") == "trip"
    ThemedDialog(
        onDismissRequest = onDismiss,
        title = { Text("${eventIcon(event)} ${event.text("title")}", fontFamily = Script, fontSize = 28.sp, color = Gold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (trip) Banner(R.drawable.art_trip, 238f / 73f)
                Text(listOf(shortDate(event.text("date")), event.text("end").takeIf { it.isNotEmpty() }?.let { "– ${shortDate(it)}" }.orEmpty(), event.text("time")).filter { it.isNotEmpty() }.joinToString(" "))
                if (event.text("location").isNotEmpty()) Text("📍 ${event.text("location")}")
                if (event.text("description").isNotEmpty()) Text(event.text("description"))
                if (trip) {
                    TripBudget(space, event)
                    Checklist(space, event.id, "Packing and bookings")
                    Text("Travel memories", style = MaterialTheme.typography.titleMedium, color = Gold)
                    space.items.live("memory").filter { it.text("trip") == event.id }.forEach { memory ->
                        Text("📸 ${memory.text("title")}")
                        memory.file()?.let { SharedMedia(space, it) }
                    }
                    TextButton(onClick = { remembering = true }) { Text("➕ Add a travel memory") }
                }
                Hint("Added by ${space.nameOf(event.slot.toLong())}")
                RoyalOutlined(onClick = { space.save("event", patchOf("done" to !event.flag("done")), event) }) {
                    Text(if (event.flag("done")) "Mark as not done" else "Mark completed")
                }
            }
        },
        confirmButton = { TextButton(onClick = { editing = true }) { Text("Edit or delete") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
    if (editing) {
        if (trip) TripEditor(space, event) { editing = false } else EventEditor(space, event) { editing = false }
    }
    if (remembering) MemoryEditor(space, trip = event.id) { remembering = false }
}

// ------------------------------------------------------------------ trips

@Composable
private fun TripBudget(space: Space, trip: Item) {
    val budget = trip.long("budget")
    val from = trip.text("date")
    val to = trip.text("end").ifEmpty { from }
    val spent = space.items.live("txn")
        .filter { it.text("type") == "expense" && it.text("category") == "Travel" && it.text("date") in from..to }
        .sumOf { it.long("amount") }
    if (budget > 0) {
        Text("👛 Budget ${Money.format(budget, space.currency)}")
        Bar((spent * 100 / budget).toInt())
        Hint("${Money.format(spent, space.currency)} of Travel expenses dated within the trip")
    }
}

@Composable
private fun Trips(space: Space) {
    var adding by rememberSaveable { mutableStateOf(false) }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val today = LocalDate.now()
    val trips = space.items.live("event").filter { it.text("type") == "trip" }
        .sortedWith(compareBy<Item> { Plans.nextDate(it, today) == null }.thenBy { it.text("date") })
    RoyalButton(onClick = { adding = true }) { Text("✈️ Plan a trip") }
    if (trips.isEmpty()) {
        Column(Modifier.fillMaxWidth().royalGlass(26)) {
            Banner(R.drawable.art_trip, 238f / 73f)
            Text("Where shall we go next?", Modifier.fillMaxWidth().padding(16.dp), color = Cream, textAlign = TextAlign.Center)
        }
    }
    trips.forEach { trip ->
        Column(Modifier.fillMaxWidth().royalGlass(26, strong = true).clickable { open = trip.id }) {
            Banner(R.drawable.art_trip, 238f / 73f) {
                Box(Modifier.align(Alignment.BottomCenter)) { Pill("${trip.text("title")} 💕", Cream) }
            }
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("📍 ${trip.text("location").ifEmpty { "Destination to be decided" }}", color = Cream)
                Text("📅 ${shortDate(trip.text("date"))}" + trip.text("end").takeIf { it.isNotEmpty() }?.let { " – ${shortDate(it)}" }.orEmpty(), color = Cream)
                if (trip.long("budget") > 0) Text("👛 ${Money.format(trip.long("budget"), space.currency)}", color = Cream)
                val next = Plans.nextDate(trip, today)
                Pill(if (trip.flag("done") || next == null) "Journey completed" else daysLeft(parseDay(trip.text("date")) ?: next))
            }
        }
    }
    if (adding) TripEditor(space) { adding = false }
    trips.firstOrNull { it.id == open }?.let { EventDetail(space, it) { open = null } }
}

@Composable
private fun Checklist(space: Space, parent: String, title: String) {
    var text by rememberSaveable(parent) { mutableStateOf("") }
    val steps = space.items.live("check").filter { it.text("parent") == parent }.sortedBy { it.createdAt }
    Text(title, style = MaterialTheme.typography.titleMedium, color = Gold)
    steps.forEach { step ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(step.flag("done"), { space.save("check", patchOf("done" to it), step) })
            Text(step.text("title"), Modifier.weight(1f), textDecoration = if (step.flag("done")) TextDecoration.LineThrough else null)
            TextButton(onClick = { space.delete(step) }) { Text("✕") }
        }
    }
    Field(text, { text = it.take(200) }, "Add an item")
    TextButton(enabled = text.isNotBlank(), onClick = {
        space.save("check", patchOf("parent" to parent, "title" to text.trim(), "done" to false))
        text = ""
    }) { Text("Add") }
}

// ------------------------------------------------------------------ tasks

@Composable
fun TaskRow(space: Space, task: Item, onClick: () -> Unit) {
    var celebrating by remember(task.id) { mutableStateOf(false) }
    val done = task.flag("done")
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp), Alignment.Center) {
            Checkbox(
                done,
                { checked ->
                    celebrating = checked
                    space.save("task", patchOf("done" to checked, "doneAt" to if (checked) System.currentTimeMillis() else 0, "doneBy" to space.mySlot), task)
                },
                colors = CheckboxDefaults.colors(checkedColor = Success, uncheckedColor = Gold, checkmarkColor = CardColour),
            )
            if (celebrating) Box(Modifier.size(48.dp)) { Celebration { celebrating = false } }
        }
        Column(Modifier.weight(1f).clickable(onClick = onClick)) {
            val mark = if (task.flag("reminder")) "🔔 " else ""
            Text(
                mark + task.text("title") + if (task.long("priority") == 3L) "  ❗" else "",
                textDecoration = if (done) TextDecoration.LineThrough else null,
                color = if (done) Cream.copy(alpha = 0.55f) else Cream,
            )
            Hint(
                listOf(
                    "For ${space.nameOf(task.long("assignee"))}",
                    listOf("", "Low", "Normal", "High").getOrElse(task.long("priority").toInt()) { "" },
                    task.text("time"),
                    if (done) "done by ${space.nameOf(task.long("doneBy"))}" else "",
                ).filter { it.isNotEmpty() }.joinToString(" · "),
            )
        }
        parseDay(task.text("date"))?.let {
            val late = Plans.isOverdue(task, LocalDateTime.now())
            Pill(if (late) "Overdue" else formatDay(it), if (late) Danger else Pink)
        }
    }
}

@Composable
private fun Tasks(space: Space, reminders: Boolean) {
    var filter by rememberSaveable(reminders) { mutableStateOf("all") }
    var who by rememberSaveable { mutableStateOf("everyone") }
    var adding by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Item?>(null) }
    val now = LocalDateTime.now()
    val mine = space.items.live("task").filter { it.flag("reminder") == reminders }.filter {
        when (who) {
            "mine" -> it.long("assignee").toInt() in listOf(0, space.mySlot)
            "theirs" -> it.long("assignee").toInt() in listOf(0, space.snapshot.partner?.slot ?: 0)
            else -> true
        }
    }
    val pending = mine.filterNot { it.flag("done") }
    val overdue = pending.filter { Plans.isOverdue(it, now) }
    val done = mine.filter { it.flag("done") }
    if (mine.isNotEmpty()) {
        Panel {
            Text("${done.size} of ${mine.size} completed", fontWeight = FontWeight.Bold)
            Bar(done.size * 100 / mine.size, Success)
        }
    }
    Chips(
        listOf("all" to "All (${mine.size})", "pending" to "Pending (${pending.size})", "overdue" to "Overdue (${overdue.size})", "done" to "Done (${done.size})"),
        filter,
    ) { filter = it }
    Chips(listOf("everyone" to "Everyone", "mine" to "Mine", "theirs" to space.partnerName), who) { who = it }
    val open = pending.sortedWith(compareBy<Item> { it.text("date").ifEmpty { "9999" } }.thenByDescending { it.long("priority") })
    val history = done.sortedByDescending { it.long("doneAt") }
    val shown = when (filter) {
        "pending" -> open
        "overdue" -> open.filter { it in overdue }
        "done" -> history
        else -> open + history
    }
    if (shown.isEmpty()) Panel { Hint("Nothing here. The kingdom is in order.") }
    shown.take(200).forEach { task -> Panel { TaskRow(space, task) { editing = task } } }
    RoyalButton(onClick = { adding = true }) { Text(if (reminders) "➕ Add reminder" else "➕ Add task") }
    if (reminders) RoyalOutlined(onClick = { space.navigate("nudges") }) { Text("💌 Love & care reminders") }
    if (adding) TaskEditor(space, reminder = reminders) { adding = false }
    editing?.let { TaskEditor(space, reminders, it) { editing = null } }
}

// ------------------------------------------------------------------ goals

val goalIcons = listOf("🎯", "✈️", "🏠", "🚗", "💍", "💰", "🎓", "👶", "🛡️", "🏝️")

@Composable
private fun Goals(space: Space) {
    var filter by rememberSaveable { mutableStateOf("active") }
    var adding by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Item?>(null) }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val goals = space.items.live("goal")
    Chips(listOf("active" to "Active", "done" to "Achieved 🏆", "shared" to "Shared", "mine" to "Mine", "theirs" to space.partnerName), filter) { filter = it }
    val shown = goals.filter {
        val complete = Plans.percent(space.items, it) >= 100
        when (filter) {
            "done" -> complete
            "shared" -> it.long("owner") == 0L
            "mine" -> it.long("owner").toInt() == space.mySlot
            "theirs" -> it.long("owner").toInt() == space.snapshot.partner?.slot
            else -> !complete
        }
    }
    if (shown.isEmpty()) Panel { Hint("No goals here yet. Dream something together.") }
    shown.forEach { goal -> GoalCard(space, goal, onMenu = { editing = goal }) { open = goal.id } }
    RoyalButton(onClick = { adding = true }) { Text("➕ Add goal") }
    goals.firstOrNull { it.id == open }?.let { GoalDetail(space, it) { open = null } }
    editing?.let { GoalEditor(space, it) { editing = null } }
    if (adding) GoalEditor(space) { adding = false }
}

@Composable
fun GoalCard(space: Space, goal: Item, onMenu: (() -> Unit)? = null, onClick: () -> Unit) {
    val percent = Plans.percent(space.items, goal)
    val target = goal.long("amount")
    Row(Modifier.fillMaxWidth().royalGlass(22, strong = true).clickable(onClick = onClick).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(if (percent >= 100) "🏆" else goal.text("icon").ifEmpty { "🎯" }, fontSize = 36.sp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(goal.text("title"), color = Cream, fontWeight = FontWeight.Bold)
            Text(if (target > 0) Money.format(target, space.currency) else "Milestones", color = Cream)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    Bar(percent, if (percent >= 30) Success else Gold)
                }
                Text("  $percent%", color = Cream, fontSize = 13.sp)
            }
            Hint(
                listOf(
                    if (target > 0) "${Money.format(Plans.saved(space.items, goal.id), space.currency)} saved" else "",
                    if (goal.long("owner") == 0L) "Shared" else space.nameOf(goal.long("owner")),
                    goal.text("date").takeIf { it.isNotEmpty() }?.let { "by ${shortDate(it)}" }.orEmpty(),
                ).filter { it.isNotEmpty() }.joinToString(" · "),
            )
        }
        if (onMenu != null) Text("⋮", Modifier.clickable(onClick = onMenu).padding(8.dp), color = Gold, fontSize = 24.sp)
    }
}

@Composable
private fun GoalDetail(space: Space, goal: Item, onDismiss: () -> Unit) {
    var editing by rememberSaveable { mutableStateOf(false) }
    var adding by rememberSaveable { mutableStateOf(false) }
    ThemedDialog(
        onDismissRequest = onDismiss,
        title = { Text("${goal.text("icon").ifEmpty { "🎯" }} ${goal.text("title")}", color = Gold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val percent = Plans.percent(space.items, goal)
                Text("$percent% complete")
                Bar(percent)
                if (goal.text("notes").isNotEmpty()) Text(goal.text("notes"))
                RoyalButton(onClick = { adding = true }) { Text("Update progress") }
                if (goal.long("amount") == 0L) Checklist(space, goal.id, "Milestones")
                Text("History", style = MaterialTheme.typography.titleMedium, color = Gold)
                space.items.live("progress").filter { it.text("goal") == goal.id }.sortedByDescending { it.createdAt }.forEach {
                    val amount = it.long("amount")
                    Hint(listOf(formatTime(it.createdAt), space.nameOf(it.slot.toLong()), if (amount != 0L) Money.format(amount, space.currency) else "", it.text("note")).filter { s -> s.isNotEmpty() }.joinToString(" · "))
                }
                RoyalOutlined(onClick = { space.save("goal", patchOf("done" to !goal.flag("done")), goal) }) {
                    Text(if (goal.flag("done")) "Reopen goal" else "Mark completed")
                }
            }
        },
        confirmButton = { TextButton(onClick = { editing = true }) { Text("Edit or delete") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
    if (editing) GoalEditor(space, goal) { editing = false }
    if (adding) {
        FormDialog(
            title = "Update progress",
            fields = listOf(
                FormField("amount", "Amount saved (${space.currency})", Type.MONEY),
                FormField("withdraw", "This is a withdrawal", Type.SWITCH, "false"),
                FormField("note", "Note"),
            ),
            onDismiss = { adding = false },
        ) { v ->
            val typed = v.getValue("amount").trim()
            val note = v.getValue("note").trim()
            val amount = if (typed.isEmpty()) 0 else Money.parse(typed) ?: return@FormDialog "Enter a valid amount."
            if (amount == 0L && note.isEmpty()) return@FormDialog "Enter an amount or a note."
            val signed = if (v["withdraw"] == "true") -amount else amount
            space.save("progress", patchOf("goal" to goal.id, "title" to goal.text("title"), "amount" to signed, "note" to note.take(500)))
            null
        }
    }
}
