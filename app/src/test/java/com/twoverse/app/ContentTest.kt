package com.twoverse.app

import com.twoverse.app.data.sync.Item
import com.twoverse.app.domain.Archive
import com.twoverse.app.domain.Chat
import com.twoverse.app.domain.Money
import com.twoverse.app.domain.Plans
import com.twoverse.app.domain.patchOf
import com.twoverse.app.domain.stableId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

private var counter = 0
private fun item(kind: String, vararg data: Pair<String, Any?>, slot: Int = 1, rev: Long = 1, deleted: Boolean = false, id: String = "i${counter++}") =
    Item(id, kind, patchOf(*data), deleted = deleted, rev = rev, createdRev = rev, createdAt = "2026-12-05T00:00:00Z", slot = slot)

class ContentTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun parsesAndPrintsMoneyExactly() {
        assertEquals(250000L, Money.parse("2,500"))
        assertEquals(10L, Money.parse("0.1"))
        listOf("", "0", "-5", "abc", "1e30", "0.001").forEach { assertNull(it, Money.parse(it)) }
        assertEquals("₹2,500.05", Money.format(250005))
        assertEquals("-₹0.50", Money.format(-50))
    }

    @Test
    fun summarisesAMonthAndWatchesBudgets() {
        fun txn(type: String, amount: Long, category: String, date: String, deleted: Boolean = false) =
            item("txn", "type" to type, "amount" to amount, "category" to category, "date" to date, deleted = deleted)
        val items = listOf(
            txn("income", 1000, "Salary", "2026-12-01"), txn("expense", 300, "Food", "2026-12-02"),
            txn("expense", 550, "Rent", "2026-12-31"), txn("expense", 999, "Food", "2026-11-30"),
            txn("expense", 999, "Food", "2026-12-03", deleted = true),
            item("budget", "category" to "Food", "amount" to 250), item("budget", "category" to "All", "amount" to 1000),
        )
        val summary = Money.summary(Money.month(items, YearMonth.of(2026, 12)))
        assertEquals(150L, summary.balance)
        assertEquals("Rent" to 550L, summary.byCategory.first())
        val budgets = Money.budgets(items, YearMonth.of(2026, 12))
        assertTrue(budgets.first { it.category == "Food" }.over)
        assertTrue(budgets.first { it.category == "All" }.near)
    }

    @Test
    fun csvNeutralisesSpreadsheetFormulas() {
        val csv = Money.csv(listOf(item("txn", "note" to "=HYPERLINK(\"x\")", "amount" to 100)))
        assertTrue(csv.contains("\"'=HYPERLINK(\"\"x\"\")\""))
    }

    @Test
    fun anniversariesRepeatAndOneOffsFinish() {
        val today = LocalDate.of(2026, 12, 5)
        val anniversary = item("event", "type" to "anniversary", "date" to "2020-02-29")
        assertEquals(LocalDate.of(2027, 2, 28), Plans.nextDate(anniversary, today))
        assertNull(Plans.nextDate(item("event", "type" to "event", "date" to "2026-12-04"), today))
        val trip = item("event", "type" to "trip", "date" to "2026-12-01", "end" to "2026-12-10")
        assertEquals(today, Plans.nextDate(trip, today))
        assertTrue(Plans.occursOn(trip, LocalDate.of(2026, 12, 10)))
    }

    @Test
    fun alarmsCoverMyTasksAndEventReminders() {
        val items = listOf(
            item("task", "title" to "mine", "assignee" to 1, "date" to "2026-12-06", "time" to "10:00"),
            item("task", "title" to "theirs", "assignee" to 2, "date" to "2026-12-06"),
            item("task", "title" to "done", "done" to true, "date" to "2026-12-06"),
            item("event", "title" to "dinner", "type" to "event", "date" to "2026-12-07", "time" to "20:00", "remind" to 60),
            item("event", "title" to "quiet", "type" to "event", "date" to "2026-12-07", "remind" to -1),
        )
        val alarms = Plans.alarms(items, 1, Instant.parse("2026-12-05T00:00:00Z"), ZoneOffset.UTC)
        assertEquals(listOf("mine", "dinner · 2026-12-07 20:00"), alarms.map { it.body })
        assertEquals(Instant.parse("2026-12-07T19:00:00Z").toEpochMilli(), alarms[1].at)
    }

    @Test
    fun overdueMeansUnfinishedAndPast() {
        val now = java.time.LocalDateTime.of(2026, 12, 5, 12, 0)
        assertTrue(Plans.isOverdue(item("task", "date" to "2026-12-04"), now))
        assertTrue(Plans.isOverdue(item("task", "date" to "2026-12-05", "time" to "11:00"), now))
        assertTrue(!Plans.isOverdue(item("task", "date" to "2026-12-05"), now))
        assertTrue(!Plans.isOverdue(item("task", "date" to "2026-12-04", "done" to true), now))
        assertTrue(!Plans.isOverdue(item("task"), now))
    }

    @Test
    fun goalProgressAddsUpFromBothPartners() {
        val goal = item("goal", "amount" to 1000, id = "g")
        val items = listOf(goal, item("progress", "goal" to "g", "amount" to 700), item("progress", "goal" to "g", "amount" to -100, slot = 2))
        assertEquals(60, Plans.percent(items, goal))
        val steps = item("goal", "amount" to 0, id = "m")
        assertEquals(50, Plans.percent(listOf(item("check", "parent" to "m", "done" to true), item("check", "parent" to "m")), steps))
    }

    @Test
    fun messageStatusAndUnreadFollowReceipts() {
        val mine = item("message", slot = 1, rev = 5)
        assertEquals(Chat.Status.WAITING, Chat.status(item("message", rev = 0), true, null))
        assertEquals(Chat.Status.SENT, Chat.status(mine, false, null))
        assertEquals(Chat.Status.DELIVERED, Chat.status(mine, false, item("receipt", "delivered" to 5, "read" to 4)))
        assertEquals(Chat.Status.READ, Chat.status(mine, false, item("receipt", "read" to 9)))
        val theirs = listOf(item("message", slot = 2, rev = 3), item("message", slot = 2, rev = 8))
        val receipt = item("receipt", "seen" to 3, id = stableId("receipt", "c", 1))
        assertEquals(1, Chat.unread(theirs + receipt, "c", 1))
    }

    @Test
    fun archiveRoundTripsRecordsAndFiles() {
        val history = """{"format":"twoverse.backup","version":1,"exported_at":"x","complete":true,"couple":{"name":"W"},"activity":[]}"""
        val media = folder.newFile().apply { writeText("photo") }
        val records = listOf(item("message", "text" to "hi"))
        val out = ByteArrayOutputStream()
        Archive.write(out, history, records, mapOf("f1" to media))
        val target = folder.newFolder()
        val contents = Archive.read(ByteArrayInputStream(out.toByteArray()), target)!!
        assertEquals(records, contents.items)
        assertEquals(history, contents.history)
        assertEquals("photo", java.io.File(target, "f1").readText())
    }

    @Test
    fun archiveRejectsForeignAndHostileFiles() {
        assertNull(Archive.read(ByteArrayInputStream("not a zip".toByteArray()), folder.newFolder()))
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { it.putNextEntry(ZipEntry("files/../../escape")); it.write(1); it.closeEntry() }
        assertNull(Archive.read(ByteArrayInputStream(out.toByteArray()), folder.newFolder()))
    }
}
