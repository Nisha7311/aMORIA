package com.twoverse.app

import com.twoverse.app.data.sync.Item
import com.twoverse.app.domain.Bills
import com.twoverse.app.domain.DueAlarms
import com.twoverse.app.domain.Money
import com.twoverse.app.domain.Nudges
import com.twoverse.app.domain.Target
import com.twoverse.app.domain.Write
import com.twoverse.app.domain.patchOf
import com.twoverse.app.domain.stableId
import com.twoverse.app.domain.text
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneOffset

private const val BILL = "00000000-0000-0000-0000-0000000000b1"
private const val NUDGE = "00000000-0000-0000-0000-0000000000a1"
private val today = LocalDate.of(2026, 12, 25)

private fun item(kind: String, id: String, vararg data: Pair<String, Any?>, slot: Int = 1) =
    Item(id, kind, patchOf(*data), createdAt = "2026-11-01T00:00:00Z", slot = slot)

private fun bill(id: String = BILL, day: Int = 25, amount: Long = 1_500_000, name: String = "Amma", start: String = "2026-12-01", enabled: Boolean = true) =
    item("recurring", id, "name" to name, "amount" to amount, "freq" to "monthly", "day" to day, "time" to "08:00", "tz" to "UTC", "start" to start, "enabled" to enabled)

/** Applies writes the way the sync engine does. */
private fun List<Item>.after(writes: List<Write>): List<Item> {
    val map = associateBy { it.id }.toMutableMap()
    writes.forEach { w ->
        val old = map[w.id]
        map[w.id] = old?.copy(data = JsonObject(old.data + w.patch), deleted = w.deleted ?: old.deleted)
            ?: Item(w.id, w.kind, w.patch, deleted = w.deleted ?: false, createdAt = "2026-12-01T00:00:00Z")
    }
    return map.values.toList()
}

class RemindersTest {
    private fun status(items: List<Item>, on: LocalDate = today) = Bills.cycle(items, items.first { it.id == BILL }, on, on)!!.status

    @Test
    fun paidCreatesExactlyOneExpenseWithTheConfiguredAmount() {
        var items = listOf(bill())
        assertEquals(Bills.Status.DUE_TODAY, status(items))
        val now = LocalDateTime.of(2026, 12, 25, 8, 5)
        items = items.after(Bills.pay(items, BILL, "2026-12", 1, now, 111))
        assertTrue(Bills.pay(items, BILL, "2026-12", 2, now, 222).isEmpty())
        val expenses = Money.month(items, YearMonth.of(2026, 12))
        assertEquals(1, expenses.size)
        assertEquals(1_500_000L, Money.summary(expenses).expense)
        assertEquals("Amma", expenses.single().text("note"))
        assertEquals(Bills.Status.PAID, status(items))
    }

    @Test
    fun snoozeSpendsNothingAndMovesToTheNextDayRepeatedly() {
        var items = listOf(bill())
        items = items.after(Bills.snooze(items, BILL, "2026-12", today.plusDays(1), 1))
        assertTrue(Money.month(items, YearMonth.of(2026, 12)).isEmpty())
        assertEquals(Bills.Status.SNOOZED, status(items))
        assertTrue(Bills.snooze(items, BILL, "2026-12", today.plusDays(1), 2).isEmpty())
        assertEquals(Bills.Status.DUE_TODAY, status(items, today.plusDays(1)))
        items = items.after(Bills.snooze(items, BILL, "2026-12", today.plusDays(2), 1))
        val cycles = items.filter { it.kind == "cycle" }
        assertEquals(1, cycles.size)
        assertEquals("2026-12-26,2026-12-27", cycles.single().text("history"))
        assertEquals(1, items.count { it.kind == "recurring" })
        // Paying afterwards clears the pending snooze.
        items = items.after(Bills.pay(items, BILL, "2026-12", 1, LocalDateTime.of(2026, 12, 27, 8, 0), 1))
        assertEquals(Bills.Status.PAID, status(items, today.plusDays(2)))
        assertTrue(Bills.snooze(items, BILL, "2026-12", today.plusDays(5), 1).isEmpty())
        assertFalse(Target.stillWanted(items, Target.Pay(BILL, "2026-12", today.plusDays(2)), Instant.parse("2026-12-27T08:00:00Z"), ZoneOffset.UTC))
    }

    @Test
    fun alarmsFollowTheSnoozeAndStopOncePaid() {
        val now = Instant.parse("2026-12-25T09:00:00Z")
        fun alarms(items: List<Item>) = DueAlarms.upcoming(items, 1, now, ZoneOffset.UTC, { "x" }, { "$it" })
        var items = listOf(bill())
        items = items.after(Bills.snooze(items, BILL, "2026-12", today.plusDays(1), 1))
        assertEquals(Instant.parse("2026-12-26T08:00:00Z").toEpochMilli(), alarms(items).single().at)
        items = items.after(Bills.pay(items, BILL, "2026-12", 1, LocalDateTime.of(2026, 12, 25, 9, 0), 1))
        assertEquals(Instant.parse("2027-01-25T08:00:00Z").toEpochMilli(), alarms(items).single().at)
    }

    @Test
    fun editingABillNeverChangesPastPayments() {
        var items = listOf(bill())
        items = items.after(Bills.pay(items, BILL, "2026-12", 1, LocalDateTime.of(2026, 12, 25, 8, 0), 1))
        items = items.after(listOf(Write("recurring", BILL, patchOf("amount" to 9, "day" to 3))))
        assertEquals(1_500_000L, Money.summary(Money.month(items, YearMonth.of(2026, 12))).expense)
        val january = Bills.history(items, items.first { it.id == BILL }, LocalDate.of(2027, 1, 10))
        assertEquals(listOf("2027-01", "2026-12"), january.map { it.key })
        assertEquals(Bills.Status.OVERDUE, january.first().status)
    }

    @Test
    fun monthTotalsMatchTheFourRegularExpensesAndInventNoDates() {
        val items = Bills.suggestions.mapIndexed { i, (name, amount, day) -> bill("id$i", day, amount, name) }
        val figures = Bills.month(items, YearMonth.of(2026, 12), LocalDate.of(2026, 12, 5))
        assertEquals(2_110_000L, figures.planned)
        assertEquals(0L, figures.paid)
        assertEquals(listOf("Chit Fund", "Train Ticket Booking", "Wi-Fi"), figures.needDates.map { it.text("name") })
        assertEquals(1, figures.cycles.size)
        assertNull(Bills.dueIn(items[1], today))
    }

    @Test
    fun shortMonthsAndOtherFrequencies() {
        assertEquals(LocalDate.of(2027, 2, 28), Bills.dueIn(bill(day = 31), LocalDate.of(2027, 2, 3)))
        val weekly = item("recurring", BILL, "freq" to "weekly", "day" to 3)
        assertEquals(LocalDate.of(2026, 12, 23), Bills.dueIn(weekly, today))
        assertEquals("2026-W52", Bills.cycleKey(weekly, today))
        val yearly = item("recurring", BILL, "freq" to "yearly", "day" to 5, "month" to 4)
        assertEquals(LocalDate.of(2026, 4, 5), Bills.dueIn(yearly, today))
    }

    private fun nudge(repeat: String, vararg extra: Pair<String, Any?>) =
        item("nudge", NUDGE, "message" to "Drink water.", "to" to 2, "date" to "2026-12-07", "time" to "11:00", "tz" to "UTC", "repeat" to repeat, *extra)

    @Test
    fun repeatRulesPickTheRightDays() {
        val monday = LocalDate.of(2026, 12, 7)
        fun days(n: Item) = (0L..13L).filter { Nudges.occurs(n, monday.plusDays(it)) }
        assertEquals(listOf(0L), days(nudge("once")))
        assertEquals(14, days(nudge("daily")).size)
        assertEquals(10, days(nudge("weekdays")).size)
        assertEquals(listOf(5L, 6L, 12L, 13L), days(nudge("weekends")))
        assertEquals(listOf(0L, 7L), days(nudge("weekly")))
        assertEquals(listOf(1L, 4L, 8L, 11L), days(nudge("days", "days" to "2,5")))
        assertEquals(listOf(0L, 3L, 6L, 9L, 12L), days(nudge("interval", "every" to 3)))
        assertFalse(Nudges.occurs(nudge("daily"), monday.minusDays(1)))
    }

    @Test
    fun doneAndSnoozeChangeOnlyThatDay() {
        var items = listOf(nudge("daily"))
        val day = LocalDate.of(2026, 12, 10)
        val at = Instant.parse("2026-12-10T11:00:30Z")
        fun state(on: LocalDate = day, now: Instant = at) = Nudges.occurrence(items, items.first { it.id == NUDGE }, on, 2, now)
        assertEquals(Nudges.State.DUE, state().state)
        items = items.after(Nudges.snooze(items, NUDGE, day, 2, 10, at.toEpochMilli()))
        assertEquals(Nudges.State.SNOOZED, state().state)
        assertFalse(Target.stillWanted(items, Target.Nudge(NUDGE, day, 2, 0), at, ZoneOffset.UTC))
        assertTrue(Target.stillWanted(items, Target.Nudge(NUDGE, day, 2, 1), at.plusSeconds(601), ZoneOffset.UTC))
        items = items.after(Nudges.done(items, NUDGE, day, 2, 5))
        assertTrue(Nudges.done(items, NUDGE, day, 2, 6).isEmpty())
        assertEquals(Nudges.State.DONE, state().state)
        assertEquals(Nudges.State.MISSED, state(day.minusDays(1)).state)
    }

    @Test
    fun onlyMyRemindersRingOnMyPhone() {
        val items = listOf(nudge("daily"))
        val now = Instant.parse("2026-12-10T00:00:00Z")
        fun count(slot: Int) = DueAlarms.upcoming(items, slot, now, ZoneOffset.UTC, { "x" }, { "$it" }).size
        assertEquals(0, count(1))
        assertEquals(8, count(2))
    }

    @Test
    fun notificationTargetsRoundTripAndRejectJunk() {
        listOf(Target.Pay(BILL, "2026-12", today), Target.Pay(BILL, "2026-W52", today), Target.Nudge(NUDGE, today, 2, 3))
            .forEach { assertEquals(it, Target.parse(Target.text(it))) }
        listOf("chat", "pay|x|2026-12|2026-12-25", "pay|$BILL|junk|2026-12-25", "nudge|$NUDGE|2026-12-25|9|0", "pay|$BILL|2026-12|nope").forEach { assertNull(it, Target.parse(it)) }
    }

    @Test
    fun thereAreAtLeastFiftyTemplatesInFiveCategories() {
        assertTrue(Nudges.templates.size >= 50)
        assertEquals(Nudges.categories.toSet(), Nudges.templates.map { it.category }.toSet())
        assertEquals(Nudges.templates.size, Nudges.templates.map { it.category to it.message }.toSet().size)
        assertEquals(stableId("payment", BILL, "2026-12"), Bills.paymentId(BILL, "2026-12"))
    }
}
