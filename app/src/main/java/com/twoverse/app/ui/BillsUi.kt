package com.twoverse.app.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.twoverse.app.data.sync.Item
import com.twoverse.app.domain.Bills
import com.twoverse.app.domain.Money
import com.twoverse.app.domain.Write
import com.twoverse.app.domain.long
import com.twoverse.app.domain.newId
import com.twoverse.app.domain.patchOf
import com.twoverse.app.domain.text
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val dayMonth = DateTimeFormatter.ofPattern("d MMM yyyy")

/** Saves rule results (payments, snoozes, reminder states) like any other change. */
fun Space.run(writes: List<Write>) {
    if (writes.isEmpty()) return
    app.scope.launch {
        app.apply(writes)
        app.syncAndNotify()
    }
}

private fun frequencyText(bill: Item): String {
    val day = bill.long("day")
    return when {
        day == 0L -> "Due date not set"
        bill.text("freq") == "weekly" -> "Every ${listOf("", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday").getOrElse(day.toInt()) { "week" }}"
        bill.text("freq") == "yearly" -> "Every year on ${day}/${bill.long("month")}"
        else -> "Every month on day $day"
    } + if (day > 0) " · ${bill.text("time").ifEmpty { "09:00" }}" else ""
}

@Composable
private fun statusColour(status: Bills.Status) = when (status) {
    Bills.Status.PAID -> Success
    Bills.Status.OVERDUE -> Danger
    Bills.Status.DUE_TODAY -> Gold
    else -> Pink
}

/** Paid and Snooze for one cycle, the same rules as the notification buttons. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CycleActions(space: Space, cycle: Bills.Cycle) {
    var later by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    if (cycle.payment != null) return
    fun snooze(until: LocalDate) {
        space.run(Bills.snooze(space.items, cycle.bill.id, cycle.key, until, space.mySlot))
        space.toast("We'll remind you on ${until.format(dayMonth)}. Still pending.")
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        RoyalButton(onClick = {
            val writes = Bills.pay(space.items, cycle.bill.id, cycle.key, space.mySlot, LocalDateTime.now(), System.currentTimeMillis())
            space.run(writes)
            space.toast(if (writes.isEmpty()) "Already paid ✓" else "Marked as Paid. Added to Expenses.")
        }) { Text("✓ Paid") }
        RoyalOutlined(onClick = { later = true }) { Text("⏰ Snooze for Later") }
    }
    if (later) {
        ThemedDialog(
            onDismissRequest = { later = false },
            title = { Text("Remind me again") },
            text = {
                Column {
                    listOf("Tomorrow (next day)" to 1L, "In 2 days" to 2L, "In 3 days" to 3L).forEach { (label, days) ->
                        TextButton(onClick = { snooze(LocalDate.now().plusDays(days)); later = false }) { Text(label) }
                    }
                    TextButton(onClick = { later = false; picking = true }) { Text("Choose a date") }
                }
            },
            confirmButton = { TextButton(onClick = { later = false }) { Text("Cancel") } },
        )
    }
    if (picking) ThemedDatePicker(LocalDate.now().plusDays(1).toString(), { picking = false }) {
        val chosen = LocalDate.parse(it)
        if (chosen.isAfter(LocalDate.now())) snooze(chosen) else space.toast("Choose a later date.")
    }
}

@Composable
fun BillEditor(space: Space, existing: Item? = null, onDismiss: () -> Unit) {
    val day = existing?.long("day") ?: 0
    FormDialog(
        title = if (existing == null) "Add recurring expense" else "Edit recurring expense",
        fields = listOf(
            FormField("name", "Expense name", initial = existing?.text("name").orEmpty()),
            FormField("amount", "Amount (${space.currency})", Type.MONEY, existing?.let { Money.plain(it.long("amount")) }.orEmpty()),
            FormField("freq", "Frequency", Type.CHOICE, existing?.text("freq")?.ifEmpty { "monthly" } ?: "monthly",
                listOf("monthly" to "Monthly", "weekly" to "Weekly", "yearly" to "Yearly")),
            FormField("day", "Due day (month: 1-31 · week: 1=Mon to 7=Sun)", initial = if (day > 0) day.toString() else ""),
            FormField("month", "Month, for yearly (1-12)", initial = existing?.long("month")?.takeIf { it > 0 }?.toString().orEmpty()),
            FormField("time", "Reminder time", Type.TIME, existing?.text("time")?.ifEmpty { "08:00" } ?: "08:00"),
            FormField("category", "Category", Type.CHOICE, existing?.text("category")?.ifEmpty { "Bills" } ?: "Bills",
                Money.categories(space.items, "expense").map { it to it }),
            FormField("enabled", "Reminders on", Type.SWITCH, (existing?.let(Bills::enabled) ?: true).toString()),
        ),
        onDismiss = onDismiss,
        onDelete = existing?.let { { space.delete(it) } },
    ) { v ->
        val name = v.getValue("name").trim()
        if (name.isEmpty()) return@FormDialog "Enter a name."
        val amount = Money.parse(v.getValue("amount")) ?: return@FormDialog "Enter an amount above zero."
        val frequency = v.getValue("freq")
        val typed = v.getValue("day").trim()
        val chosen = if (typed.isEmpty()) 0 else typed.toIntOrNull() ?: return@FormDialog "The due day must be a number."
        if (chosen !in 0..(if (frequency == "weekly") 7 else 31)) return@FormDialog "That due day does not exist."
        val month = v.getValue("month").trim().toIntOrNull() ?: 0
        if (frequency == "yearly" && chosen > 0 && month !in 1..12) return@FormDialog "Enter the month, 1 to 12."
        val moved = existing == null || existing.long("day") != chosen.toLong() || existing.text("freq") != frequency
        val fields = mutableListOf<Pair<String, Any?>>(
            "name" to name.take(80), "amount" to amount, "freq" to frequency, "day" to chosen, "month" to month,
            "time" to v.getValue("time").ifEmpty { "08:00" }, "category" to v["category"], "enabled" to (v["enabled"] == "true"),
            "tz" to ZoneId.systemDefault().id, "owner" to (existing?.long("owner") ?: 0),
        )
        // Cycles count from when the schedule was set, so earlier months are not "overdue".
        if (moved) fields += "start" to LocalDate.now().toString()
        space.save("recurring", patchOf(*fields.toTypedArray()), existing)
        null
    }
}

@Composable
private fun BillHistory(space: Space, bill: Item, onDismiss: () -> Unit) {
    ThemedDialog(
        onDismissRequest = onDismiss,
        title = { Text("${bill.text("name")} history") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val history = Bills.history(space.items, bill, LocalDate.now())
                if (history.isEmpty()) Text("No payment cycles yet.")
                history.take(60).forEach { cycle ->
                    val paid = cycle.payment
                    Text("${cycle.key} · due ${cycle.due.format(dayMonth)}", fontWeight = FontWeight.Bold)
                    Hint(
                        if (paid != null) "Paid ${Money.format(paid.long("amount"), space.currency)} on ${formatDay(paid.text("date"))} by ${space.nameOf(paid.long("paidBy"))}"
                        else Bills.dueText(cycle),
                    )
                    if (paid == null) CycleActions(space, cycle)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

/** This month's bills with their status, for the Money overview and Home. */
@Composable
fun RecurringStatus(space: Space, month: YearMonth, actions: Boolean, onOpen: () -> Unit) {
    val figures = Bills.month(space.items, month, LocalDate.now())
    if (figures.cycles.isEmpty() && figures.needDates.isEmpty()) return
    Panel("This month · recurring", onClick = onOpen) {
        Text("${Money.format(figures.paid, space.currency)} paid of ${Money.format(figures.planned, space.currency)} planned")
        Bar(if (figures.planned > 0) (figures.paid * 100 / figures.planned).toInt() else 0, Success)
        figures.cycles.take(6).forEach { cycle ->
            Column(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text((if (cycle.payment != null) "✅ " else "⭕ ") + cycle.bill.text("name"), Modifier.weight(1f))
                    Text(Money.format(cycle.bill.long("amount"), space.currency), Modifier.padding(start = 8.dp), fontSize = 13.sp)
                }
                Pill(Bills.dueText(cycle), statusColour(cycle.status))
            }
            if (actions && cycle.status in listOf(Bills.Status.DUE_TODAY, Bills.Status.OVERDUE)) CycleActions(space, cycle)
        }
        figures.needDates.forEach { Hint("${it.text("name")}: set a due date to get reminders.") }
    }
}

@Composable
fun RecurringSection(space: Space, month: YearMonth, balance: Long, spent: Long) {
    var adding by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Item?>(null) }
    var history by rememberSaveable { mutableStateOf<String?>(null) }
    val today = LocalDate.now()
    val figures = Bills.month(space.items, month, today)
    val bills = Bills.list(space.items)
    fun money(value: Long) = Money.format(value, space.currency)

    ReminderPermission(space)
    Panel("Monthly plan") {
        Text("Planned ${money(figures.planned)}", fontWeight = FontWeight.Bold)
        Bar(if (figures.planned > 0) (figures.paid * 100 / figures.planned).toInt() else 0, Success)
        Text("✅ Paid ${money(figures.paid)}")
        Text("⏳ Pending ${money(figures.pending)}")
        Text("⚠️ Overdue ${money(figures.overdue)}")
        Hint("All expenses this month ${money(spent)} · balance ${money(balance)}. Pending bills are not counted as spent.")
    }
    RoyalButton(onClick = { adding = true }) { Text("🔁 Add recurring expense") }
    val missing = Bills.suggestions.filter { (name) -> bills.none { it.text("name").equals(name, true) } }
    if (bills.isEmpty() && missing.isNotEmpty()) {
        RoyalOutlined(onClick = {
            missing.forEach { (name, amount, day) ->
                space.save(
                    "recurring",
                    patchOf("name" to name, "amount" to amount, "freq" to "monthly", "day" to day, "month" to 0, "time" to "08:00",
                        "category" to "Bills", "enabled" to true, "tz" to ZoneId.systemDefault().id, "owner" to 0, "start" to today.toString()),
                    id = newId(),
                )
            }
            space.toast("Added. Set the due dates for those without one.")
        }) { Text("Add our four regular expenses") }
        Hint("Amma ₹15,000 on the 25th; Chit Fund ₹4,500, Train Ticket Booking ₹1,000 and Wi-Fi ₹600 with dates for you to choose.")
    }
    bills.forEach { bill ->
        val open = Bills.open(space.items, bill, today)
        val paidNow = Bills.cycle(space.items, bill, today, today)?.takeIf { it.payment != null }
        Column(
            Modifier.fillMaxWidth().royalGlass(20, strong = paidNow != null).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).clickable { editing = bill }) {
                    Text(bill.text("name"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Hint(frequencyText(bill))
                }
                Text(money(bill.long("amount")), fontWeight = FontWeight.Bold)
                Switch(Bills.enabled(bill), { space.save("recurring", patchOf("enabled" to it), bill) }, Modifier.padding(start = 8.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (paidNow != null) Pill("Paid ✓ ${paidNow.key}", Success)
                if (open != null) Pill(Bills.dueText(open), statusColour(open.status)) else Pill("Set a due date", Danger)
            }
            if (open != null && open.status != Bills.Status.DISABLED) CycleActions(space, open)
            Row {
                TextButton(onClick = { editing = bill }) { Text("✏️ Edit") }
                TextButton(onClick = { history = bill.id }) { Text("🧾 History") }
            }
        }
    }
    if (adding) BillEditor(space) { adding = false }
    editing?.let { BillEditor(space, it) { editing = null } }
    bills.firstOrNull { it.id == history }?.let { BillHistory(space, it) { history = null } }
}
