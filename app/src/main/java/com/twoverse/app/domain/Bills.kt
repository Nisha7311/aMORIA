package com.twoverse.app.domain

import com.twoverse.app.data.sync.Item
import kotlinx.serialization.json.JsonObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.IsoFields
import java.time.temporal.TemporalAdjusters

/** A change to one shared record, ready for the sync engine. */
data class Write(val kind: String, val id: String, val patch: JsonObject, val deleted: Boolean? = null)

fun safeTime(value: String): LocalTime = runCatching { LocalTime.parse(value) }.getOrDefault(LocalTime.of(9, 0))

/**
 * Recurring bills. A bill is configured once; each period is a "cycle" worked out
 * from it. Payment is an ordinary expense whose id comes from bill and cycle, so a
 * cycle can never be paid twice. The database applies the same rules.
 */
object Bills {
    enum class Status(val label: String) {
        DATE_NEEDED("Set a due date"), DISABLED("Paused"), PAID("Paid ✓"), SNOOZED("Snoozed"),
        DUE_TODAY("Due today"), OVERDUE("Overdue"), UPCOMING("Upcoming"),
    }

    data class Cycle(val bill: Item, val key: String, val due: LocalDate, val status: Status, val snoozedTo: LocalDate?, val payment: Item?)

    /** Offered, never created by themselves. A due day of 0 means "not told yet". */
    val suggestions = listOf(Triple("Amma", 1_500_000L, 25), Triple("Chit Fund", 450_000L, 0), Triple("Train Ticket Booking", 100_000L, 0), Triple("Wi-Fi", 60_000L, 0))

    fun list(items: List<Item>): List<Item> = items.live("recurring").sortedBy { it.long("day").let { d -> if (d == 0L) 99 else d } }

    fun enabled(bill: Item) = bill.data["enabled"] == null || bill.flag("enabled")

    fun cycleKey(bill: Item, day: LocalDate): String = when (bill.text("freq")) {
        "weekly" -> "%04d-W%02d".format(day.get(IsoFields.WEEK_BASED_YEAR), day.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR))
        "yearly" -> "%04d".format(day.year)
        else -> YearMonth.from(day).toString()
    }

    /** The due date inside the period containing [day], or null while no date is set. */
    fun dueIn(bill: Item, day: LocalDate): LocalDate? {
        val wanted = bill.long("day").toInt()
        if (wanted < 1) return null
        return when (bill.text("freq")) {
            "weekly" -> if (wanted > 7) null else day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).plusDays(wanted - 1L)
            "yearly" -> {
                val month = YearMonth.of(day.year, bill.long("month").toInt().coerceIn(1, 12))
                month.atDay(minOf(wanted, month.lengthOfMonth()))
            }
            else -> YearMonth.from(day).let { it.atDay(minOf(wanted, it.lengthOfMonth())) }
        }
    }

    private fun next(bill: Item, day: LocalDate): LocalDate = when (bill.text("freq")) {
        "weekly" -> day.plusWeeks(1)
        "yearly" -> day.plusYears(1)
        else -> day.withDayOfMonth(1).plusMonths(1)
    }

    fun paymentId(billId: String, cycle: String) = stableId("payment", billId, cycle)
    fun cycleId(billId: String, cycle: String) = stableId("cycle", billId, cycle)

    fun cycle(items: List<Item>, bill: Item, day: LocalDate, today: LocalDate): Cycle? {
        val due = dueIn(bill, day) ?: return null
        val key = cycleKey(bill, day)
        val payment = items.firstOrNull { it.id == paymentId(bill.id, key) && !it.deleted }
        val state = items.firstOrNull { it.id == cycleId(bill.id, key) && !it.deleted }
        val snoozed = state?.date("snoozedTo")
        val effective = snoozed ?: due
        val status = when {
            payment != null -> Status.PAID
            !enabled(bill) -> Status.DISABLED
            snoozed != null && snoozed.isAfter(today) -> Status.SNOOZED
            effective == today -> Status.DUE_TODAY
            effective.isBefore(today) -> Status.OVERDUE
            else -> Status.UPCOMING
        }
        return Cycle(bill, key, due, status, snoozed, payment)
    }

    /** Every cycle from when the bill began through the period containing [today]. */
    fun history(items: List<Item>, bill: Item, today: LocalDate): List<Cycle> {
        val start = bill.date("start") ?: today
        val result = mutableListOf<Cycle>()
        var day = start
        var guard = 0
        while (guard++ < 600 && cycleKey(bill, day) <= cycleKey(bill, today)) {
            cycle(items, bill, day, today)?.let { if (!it.due.isBefore(start) || it.payment != null) result += it }
            day = next(bill, day)
        }
        return result.asReversed()
    }

    /** What needs attention now: unpaid past cycles, else the current one, else the next. */
    fun open(items: List<Item>, bill: Item, today: LocalDate): Cycle? {
        val past = history(items, bill, today)
        past.lastOrNull { it.status == Status.OVERDUE || it.status == Status.SNOOZED && it.due.isBefore(today) }?.let { return it }
        val current = cycle(items, bill, today, today)
        val begins = bill.date("start") ?: today
        if (current != null && current.status != Status.PAID && !current.due.isBefore(begins)) return current
        return cycle(items, bill, next(bill, today), today)
    }

    data class Month(val planned: Long, val paid: Long, val pending: Long, val overdue: Long, val cycles: List<Cycle>, val needDates: List<Item>)

    /** Planned and paid amounts of active bills in [month]. Pending money is not spent money. */
    fun month(items: List<Item>, month: YearMonth, today: LocalDate): Month {
        val cycles = mutableListOf<Cycle>()
        val needDates = mutableListOf<Item>()
        var planned = 0L
        list(items).forEach { bill ->
            val dated = dueIn(bill, month.atDay(1)) != null
            if (!dated) needDates += bill
            if (!enabled(bill)) return@forEach
            val days = when (bill.text("freq")) {
                "weekly" -> (1..month.lengthOfMonth()).map(month::atDay).filter { it.dayOfWeek.value == bill.long("day").toInt() }
                "yearly" -> listOfNotNull(dueIn(bill, month.atDay(1))?.takeIf { YearMonth.from(it) == month })
                else -> listOf(dueIn(bill, month.atDay(1)) ?: month.atDay(1))
            }
            planned += days.size * bill.long("amount")
            if (!dated) return@forEach
            val begins = bill.date("start") ?: today
            days.forEach { day -> cycle(items, bill, day, today)?.let { if (!it.due.isBefore(begins) || it.payment != null) cycles += it } }
        }
        val paid = cycles.filter { it.payment != null }.sumOf { it.payment!!.long("amount") }
        val unpaid = cycles.filter { it.payment == null }
        return Month(
            planned, paid, unpaid.sumOf { it.bill.long("amount") },
            unpaid.filter { it.status == Status.OVERDUE }.sumOf { it.bill.long("amount") },
            cycles.sortedBy { it.due }, needDates,
        )
    }

    /** Records the payment of one cycle. Empty if it is already paid or the bill is gone. */
    fun pay(items: List<Item>, billId: String, cycle: String, mySlot: Int, now: LocalDateTime, nowMillis: Long): List<Write> {
        val bill = items.firstOrNull { it.id == billId && it.kind == "recurring" && !it.deleted } ?: return emptyList()
        val id = paymentId(billId, cycle)
        if (items.any { it.id == id && !it.deleted }) return emptyList()
        return listOf(
            Write(
                "txn", id,
                patchOf(
                    "type" to "expense", "amount" to bill.long("amount"), "category" to bill.text("category").ifEmpty { "Bills" },
                    "date" to now.toLocalDate().toString(), "owner" to bill.long("owner"), "method" to "Recurring",
                    "note" to bill.text("name"), "recurring" to billId, "cycle" to cycle,
                    "paidAt" to nowMillis, "paidBy" to mySlot,
                ),
                deleted = false,
            ),
        )
    }

    /** Moves this cycle's reminder to [until] (normally tomorrow). Nothing is spent. */
    fun snooze(items: List<Item>, billId: String, cycle: String, until: LocalDate, mySlot: Int): List<Write> {
        if (items.none { it.id == billId && it.kind == "recurring" && !it.deleted }) return emptyList()
        if (items.any { it.id == paymentId(billId, cycle) && !it.deleted }) return emptyList()
        val id = cycleId(billId, cycle)
        val old = items.firstOrNull { it.id == id }
        if (old?.text("snoozedTo") == until.toString()) return emptyList()
        val past = old?.text("history").orEmpty().split(',').filter { it.isNotEmpty() }
        return listOf(
            Write(
                "cycle", id,
                patchOf(
                    "recurring" to billId, "cycle" to cycle, "snoozedTo" to until.toString(), "snoozedBy" to mySlot,
                    "history" to (past + until.toString()).takeLast(60).joinToString(","),
                ),
                deleted = false,
            ),
        )
    }

    private val shortDay = DateTimeFormatter.ofPattern("d MMM")
    fun dueText(cycle: Cycle): String = when {
        cycle.status == Status.PAID -> "Paid ✓"
        cycle.status == Status.SNOOZED -> "Snoozed to ${cycle.snoozedTo?.format(shortDay)}"
        else -> "${cycle.status.label} · ${cycle.due.format(shortDay)}"
    }
}
