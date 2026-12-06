package com.twoverse.app

import com.twoverse.app.data.sync.Item
import com.twoverse.app.domain.Quiet
import com.twoverse.app.domain.RState
import com.twoverse.app.domain.Routine
import com.twoverse.app.domain.RoutineMessages
import com.twoverse.app.domain.Routines
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.random.Random

private val utc = ZoneId.of("UTC")
private val kolkata = ZoneId.of("Asia/Kolkata")
private val monday = LocalDate.of(2026, 12, 7)

private fun at(day: LocalDate, h: Int, m: Int = 0, zone: ZoneId = utc) = LocalDateTime.of(day, java.time.LocalTime.of(h, m)).atZone(zone).toInstant()

private fun water(every: Int = 30, start: String = "08:00", end: String = "22:00", first: String = "") =
    Routine(id = "water", title = "Drink Water", every = every, start = start, end = end, first = first)

class RoutinesTest {
    @Test
    fun everyThirtyMinutesFromEightToTenGivesTwentyNineRings() {
        val times = Routines.times(water(30), monday)
        assertEquals(29, times.size)
        assertEquals(LocalDateTime.of(monday, java.time.LocalTime.of(8, 0)), times.first())
        assertEquals(LocalDateTime.of(monday, java.time.LocalTime.of(22, 0)), times.last())
    }

    @Test
    fun everyHourMatchesTheExampleInTheBrief() {
        val hours = Routines.times(water(60), monday).map { it.hour }
        assertEquals((8..22).toList(), hours)
    }

    @Test
    fun firstNotificationTimeStartsTheSequenceLater() {
        val times = Routines.times(water(60, first = "09:30"), monday)
        assertEquals(LocalDateTime.of(monday, java.time.LocalTime.of(9, 30)), times.first())
        assertEquals(13, times.size)
    }

    @Test
    fun repeatRulesChooseTheRightDays() {
        val saturday = monday.plusDays(5)
        assertTrue(Routines.times(water().copy(repeat = "weekdays"), saturday).isEmpty())
        assertTrue(Routines.times(water().copy(repeat = "weekdays"), monday).isNotEmpty())
        assertTrue(Routines.times(water().copy(repeat = "weekends"), monday).isEmpty())
        assertTrue(Routines.times(water().copy(repeat = "weekends"), saturday).isNotEmpty())
        val chosen = water().copy(repeat = "days", days = listOf(2, 4))
        assertTrue(Routines.times(chosen, monday).isEmpty())
        assertTrue(Routines.times(chosen, monday.plusDays(1)).isNotEmpty())
        val dates = water().copy(repeat = "dates", dates = listOf("2026-12-25"))
        assertTrue(Routines.times(dates, monday).isEmpty())
        assertTrue(Routines.times(dates, LocalDate.of(2026, 12, 25)).isNotEmpty())
    }

    @Test
    fun aWindowThatPassesMidnightRingsAfterMidnight() {
        val night = water(120, start = "22:00", end = "02:00")
        assertEquals(listOf(22, 0, 2), Routines.times(night, monday).map { it.hour })
        // The 00:00 ring belongs to Monday's cycle but happens on Tuesday.
        val next = Routines.next(night, RState(), at(monday, 22, 30), utc, Quiet())!!
        assertEquals(at(monday.plusDays(1), 0), Instant.ofEpochMilli(next.at))
    }

    @Test
    fun nextIsTheFirstFutureRingAndNeverTheCurrentOne() {
        val next = Routines.next(water(30), RState(), at(monday, 10, 10), utc, Quiet())!!
        assertEquals(at(monday, 10, 30), Instant.ofEpochMilli(next.at))
        assertFalse(next.snoozed)
        val later = Routines.next(water(30), RState(), at(monday, 10, 30), utc, Quiet())!!
        assertEquals(at(monday, 11, 0), Instant.ofEpochMilli(later.at))
    }

    @Test
    fun afterTheLastRingTheNextIsTomorrowMorning() {
        val next = Routines.next(water(30), RState(), at(monday, 22, 5), utc, Quiet())!!
        assertEquals(at(monday.plusDays(1), 8), Instant.ofEpochMilli(next.at))
    }

    @Test
    fun editingTheIntervalChangesEveryFutureRingSoOldOnesAreGone() {
        val now = at(monday, 10, 10)
        val before = Routines.next(water(30), RState(), now, utc, Quiet())!!.at
        val edited = water(60)
        val after = Routines.next(edited, RState(), now, utc, Quiet())!!.at
        assertEquals(at(monday, 11, 0).toEpochMilli(), after)
        assertNotEquals(before, after)
        // An alarm set before the edit (10:30) is no longer one of the routine's rings.
        assertFalse(Routines.isOccurrence(edited, before, utc))
        assertTrue(Routines.isOccurrence(edited, after, utc))
    }

    @Test
    fun quietHoursSilenceRingsInsideThemAcrossMidnight() {
        val quiet = Quiet(on = true, start = "21:00", end = "07:00")
        assertTrue(quiet.covers(java.time.LocalTime.of(23, 0)))
        assertTrue(quiet.covers(java.time.LocalTime.of(6, 59)))
        assertFalse(quiet.covers(java.time.LocalTime.of(7, 0)))
        assertFalse(quiet.covers(java.time.LocalTime.of(20, 59)))
        val next = Routines.next(water(60), RState(), at(monday, 20, 30), utc, quiet)!!
        // 21:00 and 22:00 are quiet, so the next ring is tomorrow at 8:00.
        assertEquals(at(monday.plusDays(1), 8), Instant.ofEpochMilli(next.at))
        assertTrue(Routines.suppressed(RState(), quiet, at(monday, 22).toEpochMilli(), utc))
    }

    @Test
    fun skippingOneRingMovesToTheFollowingOne() {
        val ten = at(monday, 10).toEpochMilli()
        val st = RState(skipped = listOf(ten))
        val next = Routines.next(water(60), st, at(monday, 9, 30), utc, Quiet())!!
        assertEquals(at(monday, 11).toEpochMilli(), next.at)
    }

    @Test
    fun pauseForTodayResumesTomorrowAndCancelsSnooze() {
        val now = at(monday, 10, 10)
        val st = RState(pausedOn = monday.toString(), snoozeAt = now.toEpochMilli() + 300_000)
        val next = Routines.next(water(60), st, now, utc, Quiet())!!
        assertEquals(at(monday.plusDays(1), 8).toEpochMilli(), next.at)
        assertFalse(next.snoozed)
    }

    @Test
    fun snoozeRingsBeforeTheNextRegularTimeThenGivesWayToIt() {
        val now = at(monday, 10, 1)
        val st = RState(snoozeAt = now.toEpochMilli() + 10 * 60_000)
        val snoozed = Routines.next(water(60), st, now, utc, Quiet())!!
        assertTrue(snoozed.snoozed)
        assertEquals(now.toEpochMilli() + 600_000, snoozed.at)
        // A 30-minute snooze lands after the next half-hourly ring (10:30), so the regular one comes first.
        val long = RState(snoozeAt = now.toEpochMilli() + 30 * 60_000)
        assertFalse(Routines.next(water(30), long, now, utc, Quiet())!!.snoozed)
    }

    @Test
    fun switchedOffOrPausedRoutinesNeverRing() {
        assertNull(Routines.next(water().copy(enabled = false), RState(), at(monday, 9), utc, Quiet()))
        assertNull(Routines.next(water(), RState(paused = true), at(monday, 9), utc, Quiet()))
    }

    @Test
    fun missedRingsAfterARestartAreFoundOnceAndNotBeforeCreation() {
        val routine = water(30).copy(createdAt = at(monday, 8).toEpochMilli())
        // Phone off from 10:00 to 11:20: 10:30, 11:00 missed; 11:20 is not a ring time.
        val st = RState(lastFired = at(monday, 10).toEpochMilli())
        val missed = Routines.missed(routine, st, at(monday, 11, 20), utc, Quiet())
        assertEquals(listOf(at(monday, 10, 30), at(monday, 11, 0)).map { it.toEpochMilli() }, missed)
        // Once reported (lastFired moved forward) they are not reported again.
        val after = st.copy(lastFired = missed.last())
        assertTrue(Routines.missed(routine, after, at(monday, 11, 20), utc, Quiet()).isEmpty())
        // A routine made at 11:00 owes nothing from before that.
        val fresh = routine.copy(createdAt = at(monday, 11, 0).toEpochMilli())
        assertTrue(Routines.missed(fresh, RState(), at(monday, 11, 20), utc, Quiet()).isEmpty())
    }

    @Test
    fun veryOldMissedRingsAreIgnoredAndRecentOnesJustDueAreNotCountedYet() {
        val routine = water(30)
        val missed = Routines.missed(routine, RState(), at(monday, 20, 0), utc, Quiet())
        assertTrue(missed.all { it >= at(monday, 17, 0).toEpochMilli() })
        assertTrue(Routines.missed(routine, RState(lastFired = at(monday, 9, 30).toEpochMilli()), at(monday, 10, 0, utc).plusSeconds(30), utc, Quiet()).isEmpty())
    }

    @Test
    fun timeZoneChangeKeepsTheWallClockTime() {
        val routine = water(60)
        val now = Instant.parse("2026-12-07T00:00:00Z")
        val inUtc = Routines.next(routine, RState(), now, utc, Quiet())!!.at
        val inIndia = Routines.next(routine, RState(), now, kolkata, Quiet())!!.at
        assertEquals(at(monday, 8, 0, utc).toEpochMilli(), inUtc)
        assertEquals(at(monday, 8, 0, kolkata).toEpochMilli(), inIndia)
        assertNotEquals(inUtc, inIndia)
    }

    @Test
    fun badSchedulesAreRefusedWithAReason() {
        assertNull(Routines.problem(water()))
        assertNotNull(Routines.problem(water().copy(title = " ")))
        assertNotNull(Routines.problem(water(every = 1)))
        assertNotNull(Routines.problem(water(every = 2000)))
        assertNotNull(Routines.problem(water().copy(start = "x")))
        assertNotNull(Routines.problem(water().copy(repeat = "days", days = emptyList())))
        assertNotNull(Routines.problem(water().copy(repeat = "dates", dates = emptyList())))
        assertNotNull(Routines.problem(water().copy(repeat = "dates", dates = listOf("tomorrow"))))
        assertNull(Routines.problem(Routines.presets.first().let { water(it.every, it.start, it.end) }))
        Routines.presets.forEach {
            assertNull(it.title, Routines.problem(Routine("p", it.title, every = it.every, start = it.start, end = it.end)))
        }
    }

    @Test
    fun scheduleTextIsReadable() {
        assertEquals("Every 30 min · 8:00 AM – 10:00 PM · Every day", Routines.scheduleText(water(30)))
        assertEquals("Every 1 hour · 8:00 AM – 10:00 PM · Weekdays", Routines.scheduleText(water(60).copy(repeat = "weekdays")))
        assertEquals("at 1:00 PM · Mon Wed", Routines.scheduleText(Routine("l", "Lunch", every = 1440, start = "13:00", end = "13:00", repeat = "days", days = listOf(1, 3))))
    }

    // ---------------------------------------------------------------- messages

    @Test
    fun titlesFindTheirTopic() {
        assertEquals("water", RoutineMessages.topicFor("Drink Water"))
        assertEquals("medicine", RoutineMessages.topicFor("Take Medicine"))
        assertEquals("wake", RoutineMessages.topicFor("Wake Up"))
        assertEquals("teeth", RoutineMessages.topicFor("Brush Teeth"))
        assertEquals("break", RoutineMessages.topicFor("Take a Break"))
        assertEquals("general", RoutineMessages.topicFor("Call Amma"))
    }

    @Test
    fun everyTopicHasEveryStyleWithSeveralLines() {
        val styles = Routines.styles.map { it.first }
        RoutineMessages.topics.forEach { topic ->
            styles.forEach { style ->
                val seen = (1..60).map { RoutineMessages.pick(topic.let { t -> if (t == "general") "Call Amma" else t }, style, random = Random(it)) }.toSet()
                assertTrue("$topic/$style has too few lines: $seen", seen.size >= 2)
            }
        }
    }

    @Test
    fun messagesRotateAndNeverRepeatBackToBack() {
        var last = ""
        val random = Random(7)
        val seen = mutableSetOf<String>()
        repeat(200) {
            val line = RoutineMessages.pick("Drink Water", "funny", last, random)
            assertNotEquals(last, line)
            seen += line
            last = line
        }
        assertTrue(seen.size >= 4)
        assertTrue("Thanni kudu boss! 😂" in seen)
    }

    @Test
    fun customTitlesFillTheGeneralLinesAndUnknownStylesFallBack() {
        assertTrue(RoutineMessages.pick("Call Amma", "funny", random = Random(1)).isNotBlank())
        assertTrue(RoutineMessages.pick("Drink Water", "no-such-style").isNotBlank())
        assertFalse(RoutineMessages.pick("Call Amma", "cute", random = Random(3)).contains("{title}"))
    }

    // ----------------------------------------------------------------- sharing

    private fun item(routine: Routine, slot: Int) =
        Item(routine.id, "routine", Routines.toPatch(routine), createdAt = "2026-12-01T08:00:00Z", slot = slot)

    @Test
    fun aSharedRoutineSurvivesTheRoundTripThroughSyncedRecords() {
        val original = water(45).copy(
            id = "11111111-1111-1111-1111-111111111111", message = "Sip!", style = "cute", repeat = "days", days = listOf(1, 3, 5),
            first = "09:00", emoji = "💧", description = "Big bottle", to = 2,
        )
        val back = Routines.fromItem(item(original, slot = 1))
        assertEquals(original.copy(shared = true, owner = 1, createdAt = Instant.parse("2026-12-01T08:00:00Z").toEpochMilli(), tz = ""), back.copy(tz = ""))
    }

    @Test
    fun onlyTheAddressedPartnerRingsASharedRoutine() {
        val forTwo = item(water().copy(id = "a", to = 2), slot = 1)
        val forBoth = item(water().copy(id = "b", to = 0), slot = 1)
        val deleted = item(water().copy(id = "c", to = 1), slot = 2).copy(deleted = true)
        val items = listOf(forTwo, forBoth, deleted)
        assertEquals(listOf("a", "b"), Routines.ringing(items, 2).map { it.id })
        assertEquals(listOf("b"), Routines.ringing(items, 1).map { it.id })
    }

    @Test
    fun answersAreOneRecordPerRingSoRepeatedTapsDoNotDuplicate() {
        val at = at(monday, 10).toEpochMilli()
        assertEquals(Routines.logId("r", at, 2), Routines.logId("r", at, 2))
        assertNotEquals(Routines.logId("r", at, 2), Routines.logId("r", at, 1))
        assertNotEquals(Routines.logId("r", at, 2), Routines.logId("r", at + 1, 2))
        val log = Item(Routines.logId("r", at, 2), "routinelog", Routines.logPatch("r", at, 2, "done", monday), createdAt = "2026-12-07T10:00:00Z", slot = 2)
        assertEquals(1, Routines.answers(listOf(log), "r", monday).size)
        assertEquals(0, Routines.answers(listOf(log), "r", monday.plusDays(1)).size)
        assertEquals(0, Routines.answers(listOf(log), "other", monday).size)
    }

    @Test
    fun doneCountsOnlyTodaysAnswers() {
        val st = RState(done = listOf(at(monday, 9).toEpochMilli(), at(monday, 10).toEpochMilli(), at(monday.minusDays(1), 10).toEpochMilli()))
        assertEquals(2, Routines.doneOn(st, monday, utc))
    }
}
