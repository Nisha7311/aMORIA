package com.twoverse.app.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.twoverse.app.data.sync.Item
import com.twoverse.app.domain.Money
import com.twoverse.app.domain.SharedFile
import com.twoverse.app.domain.file
import com.twoverse.app.domain.flag
import com.twoverse.app.domain.long
import com.twoverse.app.domain.patchOf
import com.twoverse.app.domain.stableId
import com.twoverse.app.domain.text
import java.time.LocalDate

private fun Item?.value(key: String, fallback: String = "") = this?.text(key)?.ifEmpty { fallback } ?: fallback

@Composable
fun TxnEditor(space: Space, type: String, existing: Item? = null, onDismiss: () -> Unit) {
    var receipt by remember { mutableStateOf(existing?.file()) }
    val pick = rememberFilePicker(space) { receipt = it }
    val categories = Money.categories(space.items, type)
    FormDialog(
        title = (if (existing == null) "Add " else "Edit ") + type,
        fields = listOf(
            FormField("amount", "Amount (${space.currency})", Type.MONEY, existing?.let { Money.plain(it.long("amount")) }.orEmpty()),
            FormField("category", "Category", Type.CHOICE, existing.value("category", categories.first()), categories.map { it to it }),
            FormField("date", "Date", Type.DATE, existing.value("date", LocalDate.now().toString())),
            FormField("owner", "Shared or individual", Type.CHOICE, existing?.long("owner")?.toString() ?: "0",
                space.people.map { if (it.first == "0") "0" to "Shared" else it }),
            FormField("method", "Payment method", Type.CHOICE, existing.value("method", "UPI"),
                listOf("UPI", "Cash", "Card", "Bank").map { it to it }),
            FormField("note", "Note", initial = existing.value("note")),
        ),
        onDismiss = onDismiss,
        onDelete = existing?.let { { space.delete(it) } },
        extra = {
            RoyalOutlined(onClick = { pick(arrayOf("image/*", "application/pdf")) }) {
                Text(receipt?.let { "📎 ${it.name}" } ?: "Attach receipt (optional)")
            }
        },
    ) { v ->
        val amount = Money.parse(v.getValue("amount")) ?: return@FormDialog "Enter an amount above zero."
        if (v.getValue("date").isEmpty()) return@FormDialog "Choose a date."
        val fields = mutableListOf<Pair<String, Any?>>(
            "type" to type, "amount" to amount, "category" to v["category"], "date" to v["date"],
            "owner" to v.getValue("owner").toInt(), "method" to v["method"], "note" to v.getValue("note").trim().take(500),
        )
        receipt?.let { fields += "file" to it.toJson() }
        space.save("txn", patchOf(*fields.toTypedArray()), existing)
        null
    }
}

@Composable
fun BudgetEditor(space: Space, existing: Item? = null, onDismiss: () -> Unit) {
    val categories = listOf("All") + Money.categories(space.items, "expense")
    FormDialog(
        title = "Monthly budget",
        fields = buildList {
            if (existing == null) add(FormField("category", "Category", Type.CHOICE, "All", categories.map { it to it }))
            add(FormField("amount", "Limit per month (${space.currency})", Type.MONEY, existing?.let { Money.plain(it.long("amount")) }.orEmpty()))
        },
        onDismiss = onDismiss,
        onDelete = existing?.let { { space.delete(it) } },
    ) { v ->
        val amount = Money.parse(v.getValue("amount")) ?: return@FormDialog "Enter an amount above zero."
        val category = existing?.text("category") ?: v.getValue("category")
        val id = space.items.firstOrNull { it.kind == "budget" && it.text("category") == category }?.id
            ?: stableId("budget", space.state.coupleId, category)
        val old = space.items.firstOrNull { it.id == id }
        space.save("budget", patchOf("category" to category, "amount" to amount), old, id, deleted = false)
        null
    }
}

@Composable
fun CategoryEditor(space: Space, existing: Item? = null, onDismiss: () -> Unit) {
    FormDialog(
        title = "Custom category",
        fields = listOf(
            FormField("name", "Name", initial = existing.value("name")),
            FormField("type", "For", Type.CHOICE, existing.value("type", "expense"), listOf("expense" to "Expenses", "income" to "Income")),
        ),
        onDismiss = onDismiss,
        onDelete = existing?.let { { space.delete(it) } },
    ) { v ->
        val name = v.getValue("name").trim()
        if (name.length !in 1..30 || name == "All") return@FormDialog "Enter a name of up to 30 characters."
        space.save("category", patchOf("name" to name, "type" to v["type"]), existing)
        null
    }
}

@Composable
fun TaskEditor(space: Space, reminder: Boolean, existing: Item? = null, onDismiss: () -> Unit) {
    val isReminder = existing?.flag("reminder") ?: reminder
    FormDialog(
        title = (if (existing == null) "New " else "Edit ") + if (isReminder) "reminder" else "task",
        fields = listOf(
            FormField("title", "What needs doing", initial = existing.value("title")),
            FormField("assignee", "For", Type.CHOICE, existing?.long("assignee")?.toString() ?: "0", space.people),
            FormField("date", "Due date", Type.DATE, existing?.text("date") ?: if (isReminder) LocalDate.now().toString() else ""),
            FormField("time", "Time", Type.TIME, existing.value("time")),
            FormField("priority", "Priority", Type.CHOICE, existing?.long("priority")?.toString() ?: "2",
                listOf("1" to "Low", "2" to "Normal", "3" to "High")),
            FormField("notes", "Notes", Type.LONG_TEXT, existing.value("notes")),
        ),
        onDismiss = onDismiss,
        onDelete = existing?.let { { space.delete(it) } },
    ) { v ->
        val title = v.getValue("title").trim()
        if (title.isEmpty()) return@FormDialog "Enter a title."
        if (isReminder && v.getValue("date").isEmpty()) return@FormDialog "A reminder needs a date."
        space.save(
            "task",
            patchOf(
                "title" to title.take(200), "assignee" to v.getValue("assignee").toInt(), "date" to v["date"],
                "time" to v["time"], "priority" to v.getValue("priority").toInt(),
                "notes" to v.getValue("notes").take(2000), "reminder" to isReminder,
            ),
            existing,
        )
        null
    }
}

val eventTypes = listOf(
    "event" to "📅 Event", "appointment" to "🩺 Appointment", "anniversary" to "💍 Anniversary",
    "birthday" to "🎂 Birthday", "important" to "⭐ Important date", "trip" to "✈️ Trip",
)

@Composable
fun EventEditor(space: Space, existing: Item? = null, type: String = "event", day: LocalDate = LocalDate.now(), onDismiss: () -> Unit) {
    FormDialog(
        title = if (existing == null) "New plan" else "Edit plan",
        fields = listOf(
            FormField("title", "Title", initial = existing.value("title")),
            FormField("type", "Type", Type.CHOICE, existing.value("type", type), eventTypes),
            FormField("date", "Date", Type.DATE, existing.value("date", day.toString())),
            FormField("time", "Time", Type.TIME, existing.value("time")),
            FormField("end", "End date (trips)", Type.DATE, existing.value("end")),
            FormField("location", "Location", initial = existing.value("location")),
            FormField("description", "Description or itinerary", Type.LONG_TEXT, existing.value("description")),
            FormField("remind", "Remind us", Type.CHOICE, existing?.long("remind")?.toString() ?: "60",
                listOf("-1" to "Never", "0" to "On time", "60" to "1 hour before", "1440" to "1 day before", "10080" to "1 week before")),
        ),
        onDismiss = onDismiss,
        onDelete = existing?.let { { space.delete(it) } },
    ) { v ->
        val title = v.getValue("title").trim()
        val date = v.getValue("date")
        val end = v.getValue("end")
        if (title.isEmpty()) return@FormDialog "Enter a title."
        if (date.isEmpty()) return@FormDialog "Choose a date."
        if (end.isNotEmpty() && end < date) return@FormDialog "The end date is before the start."
        space.save(
            "event",
            patchOf(
                "title" to title.take(200), "type" to v["type"], "date" to date, "time" to v["time"], "end" to end,
                "location" to v.getValue("location").take(200), "description" to v.getValue("description").take(4000),
                "remind" to v.getValue("remind").toInt(),
            ),
            existing,
        )
        null
    }
}

@Composable
fun GoalEditor(space: Space, existing: Item? = null, onDismiss: () -> Unit) {
    FormDialog(
        title = if (existing == null) "New goal" else "Edit goal",
        fields = listOf(
            FormField("title", "Goal", initial = existing.value("title")),
            FormField("icon", "Symbol", Type.CHOICE, existing.value("icon", "🎯"), goalIcons.map { it to it }),
            FormField("target", "Target amount (leave empty for milestones)", Type.MONEY,
                existing?.long("amount")?.takeIf { it > 0 }?.let(Money::plain).orEmpty()),
            FormField("owner", "Whose goal", Type.CHOICE, existing?.long("owner")?.toString() ?: "0", space.people),
            FormField("date", "Target date", Type.DATE, existing.value("date")),
            FormField("notes", "Notes", Type.LONG_TEXT, existing.value("notes")),
        ),
        onDismiss = onDismiss,
        onDelete = existing?.let { { space.delete(it) } },
    ) { v ->
        val title = v.getValue("title").trim()
        if (title.isEmpty()) return@FormDialog "Enter a title."
        val typed = v.getValue("target").trim()
        val target = if (typed.isEmpty()) 0 else Money.parse(typed) ?: return@FormDialog "Enter a valid target amount."
        space.save(
            "goal",
            patchOf(
                "title" to title.take(200), "icon" to v["icon"], "amount" to target, "owner" to v.getValue("owner").toInt(),
                "date" to v["date"], "notes" to v.getValue("notes").take(2000),
            ),
            existing,
        )
        null
    }
}

@Composable
fun MemoryEditor(space: Space, existing: Item? = null, trip: String? = null, onDismiss: () -> Unit) {
    var media by remember { mutableStateOf<SharedFile?>(existing?.file()) }
    val pick = rememberFilePicker(space) { media = it }
    FormDialog(
        title = if (existing == null) "New memory" else "Edit memory",
        fields = listOf(
            FormField("title", "Title", initial = existing.value("title")),
            FormField("date", "Date", Type.DATE, existing.value("date", LocalDate.now().toString())),
            FormField("description", "Caption or note", Type.LONG_TEXT, existing.value("description")),
            FormField("special", "Special moment 💖", Type.SWITCH, (existing?.flag("special") ?: false).toString()),
        ),
        onDismiss = onDismiss,
        onDelete = existing?.let { { space.delete(it) } },
        extra = {
            RoyalOutlined(onClick = { pick(arrayOf("image/*", "video/*", "application/pdf")) }) {
                Text(media?.let { "📎 ${it.name}" } ?: "Choose photo or video")
            }
        },
    ) { v ->
        val title = v.getValue("title").trim()
        if (title.isEmpty()) return@FormDialog "Enter a title."
        if (v.getValue("date").isEmpty()) return@FormDialog "Choose a date."
        val fields = mutableListOf<Pair<String, Any?>>(
            "title" to title.take(200), "date" to v["date"], "description" to v.getValue("description").take(4000),
            "special" to (v["special"] == "true"),
        )
        media?.let { fields += "file" to it.toJson() }
        trip?.let { fields += "trip" to it }
        space.save("memory", patchOf(*fields.toTypedArray()), existing)
        null
    }
}

@Composable
fun QuickEditor(space: Space, existing: Item? = null, onDismiss: () -> Unit) {
    FormDialog(
        title = "Custom quick message",
        fields = listOf(FormField("text", "Message", initial = existing.value("text"))),
        onDismiss = onDismiss,
        onDelete = existing?.let { { space.delete(it) } },
    ) { v ->
        val text = v.getValue("text").trim()
        if (text.length !in 1..200) return@FormDialog "Enter up to 200 characters."
        space.save("quick", patchOf("text" to text), existing)
        null
    }
}

@Composable
fun TripEditor(space: Space, existing: Item? = null, day: LocalDate = LocalDate.now(), onDismiss: () -> Unit) {
    FormDialog(
        title = if (existing == null) "Plan a trip ✈️" else "Edit trip",
        fields = listOf(
            FormField("title", "Trip name", initial = existing.value("title", "Our Next Trip")),
            FormField("location", "📍 Destination", initial = existing.value("location")),
            FormField("date", "From", Type.DATE, existing.value("date", day.toString())),
            FormField("end", "Until", Type.DATE, existing.value("end")),
            FormField("budget", "👛 Budget (${space.currency})", Type.MONEY, existing?.long("budget")?.takeIf { it > 0 }?.let(Money::plain).orEmpty()),
            FormField("description", "Itinerary and bookings", Type.LONG_TEXT, existing.value("description")),
            FormField("remind", "Remind us", Type.CHOICE, existing?.long("remind")?.toString() ?: "1440",
                listOf("-1" to "Never", "1440" to "1 day before", "10080" to "1 week before")),
        ),
        onDismiss = onDismiss,
        onDelete = existing?.let { { space.delete(it) } },
    ) { v ->
        val title = v.getValue("title").trim()
        val date = v.getValue("date")
        val end = v.getValue("end")
        if (title.isEmpty()) return@FormDialog "Name the trip."
        if (date.isEmpty()) return@FormDialog "Choose a start date."
        if (end.isNotEmpty() && end < date) return@FormDialog "The end date is before the start."
        val typed = v.getValue("budget").trim()
        val budget = if (typed.isEmpty()) 0 else Money.parse(typed) ?: return@FormDialog "Enter a valid budget."
        space.save(
            "event",
            patchOf(
                "title" to title.take(200), "type" to "trip", "location" to v.getValue("location").take(200), "date" to date,
                "end" to end, "budget" to budget, "description" to v.getValue("description").take(4000),
                "remind" to v.getValue("remind").toInt(),
            ),
            existing,
        )
        null
    }
}
