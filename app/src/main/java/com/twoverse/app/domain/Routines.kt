package com.twoverse.app.domain

import com.twoverse.app.data.sync.Item
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * A repeating "assistant" reminder: the same message several times a day, at a fixed
 * interval between a start and an end time (drink water, take a break, ...).
 *
 * A routine is either personal (kept only on this phone, never uploaded) or shared
 * (kept in the couple's synchronised records, so the partner it is addressed to rings it).
 */
@Serializable
data class Routine(
    val id: String,
    val title: String,
    val emoji: String = "🔔",
    val description: String = "",
    /** Own wording. When empty, a message is picked from the library for [style]. */
    val message: String = "",
    val style: String = "funny",
    /** Minutes between notifications. */
    val every: Int = 60,
    /** "HH:mm". The window in which notifications ring. An end before the start runs past midnight. */
    val start: String = "08:00",
    val end: String = "22:00",
    /** "HH:mm" of the first notification of the day; empty means [start]. */
    val first: String = "",
    /** daily, weekdays, weekends, days (see [days]) or dates (see [dates]). */
    val repeat: String = "daily",
    /** ISO weekday numbers, 1 = Monday. */
    val days: List<Int> = emptyList(),
    /** ISO dates, for repeat = dates. */
    val dates: List<String> = emptyList(),
    /** Zone the routine was made in. Rings follow the phone's current zone, so 8 AM stays 8 AM. */
    val tz: String = "",
    val enabled: Boolean = true,
    /** Shared routines only: 0 = both partners, otherwise the slot (1 or 2) that rings. */
    val to: Int = 0,
    /** Shared routines only: the slot of the partner who made it. */
    val owner: Int = 0,
    val shared: Boolean = false,
    /** Epoch millis; nothing earlier than this is ever counted as missed. */
    val createdAt: Long = 0,
)

/** What this phone remembers about one routine. Never uploaded. */
@Serializable
data class RState(
    /** The latest notification this phone showed, so none is shown twice. */
    val lastFired: Long = 0,
    /** When a snoozed notification should ring again; 0 = none. */
    val snoozeAt: Long = 0,
    val skipped: List<Long> = emptyList(),
    /** ISO date this routine is paused for ("pause for today"); it resumes the next day. */
    val pausedOn: String = "",
    /** Paused until resumed by hand. */
    val paused: Boolean = false,
    val done: List<Long> = emptyList(),
    val lastMessage: String = "",
    val missed: Int = 0,
)

/** Do Not Disturb: nothing rings between [start] and [end] (which may pass midnight). */
@Serializable
data class Quiet(val on: Boolean = false, val start: String = "22:00", val end: String = "07:00") {
    fun covers(time: LocalTime): Boolean {
        if (!on) return false
        val s = runCatching { LocalTime.parse(start) }.getOrNull() ?: return false
        val e = runCatching { LocalTime.parse(end) }.getOrNull() ?: return false
        return when {
            s == e -> false
            s.isBefore(e) -> !time.isBefore(s) && time.isBefore(e)
            else -> !time.isBefore(s) || time.isBefore(e)
        }
    }
}

/** The next time a routine rings. [snoozed] is true for a snooze rather than a scheduled time. */
data class Next(val at: Long, val snoozed: Boolean)

object Routines {
    /** Shorter would flood the phone and Android would start to throttle it. */
    const val MIN_EVERY = 5

    /** One system alarm is held per routine, so this is a sanity limit rather than a platform one. */
    const val MAX_ROUTINES = 100
    private const val MAX_PER_DAY = 288

    val intervals: List<Pair<Int, String>> = listOf(
        5 to "5 min", 10 to "10 min", 15 to "15 min", 20 to "20 min", 30 to "30 min", 45 to "45 min",
        60 to "1 hour", 120 to "2 hours", 180 to "3 hours", 240 to "4 hours", 360 to "6 hours", 480 to "8 hours",
    )

    val styles: List<Pair<String, String>> = listOf(
        "funny" to "😂 Funny", "cute" to "🥰 Cute", "romantic" to "💘 Romantic",
        "savage" to "😈 Savage", "caring" to "🤗 Caring", "motivational" to "💪 Motivational",
    )

    val repeats: List<Pair<String, String>> = listOf(
        "daily" to "Every day", "weekdays" to "Weekdays", "weekends" to "Weekends",
        "days" to "Chosen days", "dates" to "Custom dates",
    )

    val snoozes = listOf(5, 10, 15, 30)

    /** Quick starting points: title, emoji, interval, start, end. */
    data class Preset(val title: String, val emoji: String, val every: Int, val start: String, val end: String)

    val presets = listOf(
        Preset("Drink Water", "💧", 60, "08:00", "22:00"), Preset("Breakfast", "🍳", 1440, "08:30", "08:30"),
        Preset("Lunch", "🍱", 1440, "13:00", "13:00"), Preset("Dinner", "🍽️", 1440, "20:00", "20:00"),
        Preset("Take Medicine", "💊", 480, "08:00", "22:00"), Preset("Exercise", "🏋️", 1440, "18:00", "18:00"),
        Preset("Walking", "🚶", 1440, "17:30", "17:30"), Preset("Sleep", "😴", 1440, "22:30", "22:30"),
        Preset("Wake Up", "⏰", 1440, "06:30", "06:30"), Preset("Brush Teeth", "🪥", 1440, "07:00", "07:00"),
        Preset("Skincare", "🧴", 1440, "21:30", "21:30"), Preset("Study", "📚", 120, "17:00", "21:00"),
        Preset("Take a Break", "🧘", 60, "10:00", "18:00"),
    )

    val emojis = listOf(
        "💧", "🍳", "🍱", "🍽️", "💊", "🏋️", "🚶", "😴", "⏰", "🪥", "🧴", "📚", "🧘", "☕", "🍎", "👀",
        "🧍", "🧹", "🌱", "📞", "💌", "🔔", "🎯", "🌙",
    )

    fun intervalLabel(minutes: Int): String = intervals.firstOrNull { it.first == minutes }?.second ?: when {
        minutes < 60 -> "$minutes min"
        minutes % 60 == 0 -> if (minutes == 60) "1 hour" else "${minutes / 60} hours"
        else -> "${minutes / 60} h ${minutes % 60} min"
    }

    fun minutesOf(time: String): Int? = runCatching { LocalTime.parse(time) }.getOrNull()?.let { it.hour * 60 + it.minute }

    /** "13:05" -> "1:05 PM". Fixed wording, independent of the phone's language. */
    fun clock(time: String): String {
        val m = minutesOf(time) ?: return time
        val h = m / 60
        return "${if (h % 12 == 0) 12 else h % 12}:${"%02d".format(m % 60)} ${if (h < 12) "AM" else "PM"}"
    }

    fun runsOn(r: Routine, day: LocalDate): Boolean = when (r.repeat) {
        "weekdays" -> day.dayOfWeek.value <= 5
        "weekends" -> day.dayOfWeek.value >= 6
        "days" -> day.dayOfWeek.value in r.days
        "dates" -> day.toString() in r.dates
        else -> true
    }

    /** Every notification time of the routine for one day, in order. */
    fun times(r: Routine, day: LocalDate): List<LocalDateTime> {
        if (!runsOn(r, day)) return emptyList()
        val s = minutesOf(r.start) ?: return emptyList()
        var e = minutesOf(r.end) ?: return emptyList()
        if (e < s) e += 1440
        var m = minutesOf(r.first.ifBlank { r.start }) ?: s
        if (m < s) m = if (e >= 1440 && m + 1440 <= e) m + 1440 else s
        val step = r.every.coerceAtLeast(1)
        val base = day.atStartOfDay()
        val out = ArrayList<LocalDateTime>()
        while (m <= e && out.size < MAX_PER_DAY) {
            out += base.plusMinutes(m.toLong())
            m += step
        }
        return out
    }

    private fun millis(time: LocalDateTime, zone: ZoneId) = time.atZone(zone).toInstant().toEpochMilli()

    /** What is wrong with the routine, in words for the person, or null if it is fine. */
    fun problem(r: Routine): String? {
        if (r.title.isBlank()) return "Give the reminder a name."
        if (r.every < MIN_EVERY) return "The shortest repeat is every $MIN_EVERY minutes."
        if (r.every > 1440) return "The longest repeat is once a day (1440 minutes)."
        if (minutesOf(r.start) == null) return "Choose a start time."
        if (minutesOf(r.end) == null) return "Choose an end time."
        if (r.first.isNotBlank() && minutesOf(r.first) == null) return "The first notification time is not valid."
        if (r.repeat == "days" && r.days.isEmpty()) return "Pick at least one day."
        if (r.repeat == "dates" && r.dates.isEmpty()) return "Add at least one date."
        if (r.dates.any { runCatching { LocalDate.parse(it) }.isFailure }) return "Dates must look like 2026-12-31."
        val probe = if (r.repeat == "dates") LocalDate.parse(r.dates.first()) else LocalDate.of(2026, 1, 5)
        val any = (0..6).any { times(r, probe.plusDays(it.toLong())).isNotEmpty() }
        if (!any) return "That schedule never rings. Check the first time, start and end."
        return null
    }

    private fun allowed(st: RState, quiet: Quiet, time: LocalDateTime, at: Long) =
        at !in st.skipped && time.toLocalDate().toString() != st.pausedOn && !quiet.covers(time.toLocalTime())

    /** The next ring after [now], counting a snooze, skips, pause-for-today and quiet hours. */
    fun next(r: Routine, st: RState, now: Instant, zone: ZoneId, quiet: Quiet): Next? {
        if (!r.enabled || st.paused) return null
        val nowMs = now.toEpochMilli()
        val today = now.atZone(zone).toLocalDate()
        var regular: Long? = null
        var day = today.minusDays(1)
        val last = today.plusDays(370)
        while (regular == null && !day.isAfter(last)) {
            for (time in times(r, day)) {
                val at = millis(time, zone)
                if (at > nowMs && allowed(st, quiet, time, at)) {
                    regular = at
                    break
                }
            }
            day = day.plusDays(1)
        }
        val snooze = st.snoozeAt.takeIf { it > nowMs && today.toString() != st.pausedOn }
        return when {
            snooze != null && (regular == null || snooze < regular) -> Next(snooze, true)
            regular != null -> Next(regular, false)
            else -> null
        }
    }

    /** True if [at] is one of the routine's scheduled times (so an alarm made before an edit can be ignored). */
    fun isOccurrence(r: Routine, at: Long, zone: ZoneId): Boolean {
        val day = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
        return listOf(day.minusDays(1), day).any { d -> times(r, d).any { millis(it, zone) == at } }
    }

    /** Whether the person asked for nothing to ring at [at] since the alarm was set. */
    fun suppressed(st: RState, quiet: Quiet, at: Long, zone: ZoneId): Boolean {
        val time = Instant.ofEpochMilli(at).atZone(zone).toLocalDateTime()
        return at in st.skipped || time.toLocalDate().toString() == st.pausedOn || quiet.covers(time.toLocalTime())
    }

    /**
     * Times that should have rung but did not (phone off, restarted, alarm lost): the last
     * [maxAgeMinutes] only, never before the routine existed, and never ones shown or answered.
     */
    fun missed(r: Routine, st: RState, now: Instant, zone: ZoneId, quiet: Quiet, maxAgeMinutes: Int = 180): List<Long> {
        if (!r.enabled || st.paused) return emptyList()
        val nowMs = now.toEpochMilli()
        val from = maxOf(st.lastFired, nowMs - maxAgeMinutes * 60_000L, r.createdAt)
        val until = nowMs - 120_000L
        if (until <= from) return emptyList()
        val first = Instant.ofEpochMilli(from).atZone(zone).toLocalDate().minusDays(1)
        val today = now.atZone(zone).toLocalDate()
        val found = ArrayList<Long>()
        var day = first
        while (!day.isAfter(today)) {
            for (time in times(r, day)) {
                val at = millis(time, zone)
                if (at > from && at <= until && at !in st.done && allowed(st, quiet, time, at)) found += at
            }
            day = day.plusDays(1)
        }
        return found.distinct().sorted()
    }

    fun doneOn(st: RState, day: LocalDate, zone: ZoneId): Int =
        st.done.count { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() == day }

    fun scheduleText(r: Routine): String {
        val when_ = when (r.repeat) {
            "weekdays" -> "Weekdays"
            "weekends" -> "Weekends"
            "days" -> r.days.sorted().joinToString(" ") { dayName(it) }
            "dates" -> "${r.dates.size} date${if (r.dates.size == 1) "" else "s"}"
            else -> "Every day"
        }
        val window = if (r.start == r.end || r.every >= 1440) "at ${clock(r.start)}" else "${clock(r.start)} – ${clock(r.end)}"
        val each = if (r.every >= 1440) "" else "Every ${intervalLabel(r.every)} · "
        return "$each$window · $when_"
    }

    fun dayName(iso: Int) = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun").getOrElse(iso - 1) { "?" }

    // ------------------------------------------------------------ shared routines

    fun toPatch(r: Routine) = patchOf(
        "title" to r.title, "emoji" to r.emoji, "description" to r.description, "message" to r.message,
        "style" to r.style, "every" to r.every, "start" to r.start, "end" to r.end, "first" to r.first,
        "repeat" to r.repeat, "days" to r.days.joinToString(","), "dates" to r.dates.joinToString(","),
        "tz" to r.tz, "enabled" to r.enabled, "to" to r.to,
    )

    fun fromItem(item: Item): Routine = Routine(
        id = item.id, title = item.text("title"), emoji = item.text("emoji").ifEmpty { "🔔" },
        description = item.text("description"), message = item.text("message"),
        style = item.text("style").ifEmpty { "funny" }, every = item.long("every").toInt().takeIf { it > 0 } ?: 60,
        start = item.text("start").ifEmpty { "08:00" }, end = item.text("end").ifEmpty { "22:00" },
        first = item.text("first"), repeat = item.text("repeat").ifEmpty { "daily" },
        days = item.text("days").split(',').mapNotNull { it.trim().toIntOrNull() },
        dates = item.text("dates").split(',').map { it.trim() }.filter { it.isNotEmpty() },
        tz = item.text("tz"), enabled = item.data["enabled"] == null || item.flag("enabled"),
        to = item.long("to").toInt(), owner = item.slot, shared = true,
        createdAt = runCatching { Instant.parse(item.createdAt).toEpochMilli() }.getOrDefault(0),
    )

    /** The shared routines this phone (slot [mySlot]) must ring. */
    fun ringing(items: List<Item>, mySlot: Int): List<Routine> =
        items.live("routine").map(::fromItem).filter { it.to == 0 || it.to == mySlot }

    /** One answer to one notification, visible to the partner who made the routine. */
    fun logId(routine: String, at: Long, slot: Int) = stableId("routinelog", routine, at, slot)

    fun logPatch(routine: String, at: Long, slot: Int, state: String, date: LocalDate) =
        patchOf("routine" to routine, "at" to at, "slot" to slot, "state" to state, "date" to date.toString())

    /** Answers recorded for a shared routine on one day: state per slot. */
    fun answers(items: List<Item>, routine: String, day: LocalDate): List<Item> =
        items.live("routinelog").filter { it.text("routine") == routine && it.text("date") == day.toString() }
}
