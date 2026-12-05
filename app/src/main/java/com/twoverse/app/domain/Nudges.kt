package com.twoverse.app.domain

import com.twoverse.app.data.sync.Item
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** Scheduled love, care and fun reminders one partner sends the other (or both). */
object Nudges {
    data class Template(val category: String, val emoji: String, val message: String, val time: String = "09:00", val repeat: String = "daily")

    val categories = listOf("Health & Care", "Love & Romance", "Funny & Naughty", "Cute & Emotional", "Daily Routine")

    val repeats = listOf(
        "once" to "One time", "daily" to "Every day", "weekdays" to "Weekdays", "weekends" to "Weekends",
        "weekly" to "Weekly", "days" to "Chosen days", "interval" to "Every few days",
    )

    private fun group(category: String, vararg entries: String) = entries.map {
        val (emoji, message, time) = it.split('|')
        Template(category, emoji, message, time)
    }

    val templates: List<Template> =
        group("Health & Care",
            "💧|Drink water.|11:00", "🍳|Have breakfast.|08:30", "🍱|Don't skip lunch.|13:00", "🧘|Take a break.|16:00",
            "😴|Get enough sleep.|22:30", "💗|Take care of yourself.|10:00", "👀|Rest your eyes for a minute.|15:00", "🚶|Time for a short walk.|17:30",
            "💊|Don't forget your medicine.|09:00", "🧍|Sit up straight, love.|14:00", "🍎|Eat something healthy.|11:30") +
        group("Love & Romance",
            "❤️|I love you.|09:00", "🥺|I miss you.|15:00", "😘|Send me a kiss.|20:00", "🌟|You are my favourite person.|12:00",
            "💭|Thinking about you.|16:30", "🤗|Sending you a virtual hug.|18:00", "🌹|I'd choose you again today.|10:30", "💌|Tell me one thing you love about us.|21:00",
            "💞|Can't wait to see you.|17:00", "🎶|Play our song and think of me.|19:30", "✨|You make ordinary days special.|13:30") +
        group("Funny & Naughty",
            "👑|Your princess demands attention.|17:00", "💻|Stop working and miss me.|15:30", "🤗|Daily hug tax is pending.|19:00", "🙃|Don't forget your favourite idiot.|12:30",
            "🚨|Warning: Someone is missing you.|14:30", "📣|Your partner needs attention immediately.|18:30", "🍫|Chocolate payment is overdue.|20:30", "📵|Put the phone down... after replying to me.|21:30",
            "🕵️|Report: you have not complimented me today.|16:00", "🧸|Cuddle quota not met.|22:00", "😏|I'm waiting for that good-morning text.|08:15") +
        group("Cute & Emotional",
            "😊|Smile, someone loves you.|10:00", "🏡|You are my safe place.|21:00", "🐣|Just checking on my favourite human.|14:00", "🌞|Good morning, sunshine.|07:30",
            "🌙|Good night, my love.|22:45", "🤍|I'm proud of you.|11:00", "🫶|Whatever today brings, we're a team.|08:45", "🌈|It's okay to have a slow day.|13:00",
            "🥰|You looked lovely in my thoughts today.|16:45", "🕯️|Breathe. I'm with you.|19:00") +
        group("Daily Routine",
            "⏰|Wake up reminder.|06:30", "🥣|Breakfast reminder.|08:30", "🍛|Lunch reminder.|13:00", "🌆|Evening check-in.|18:00",
            "🍽️|Dinner reminder.|20:30", "🛌|Goodnight reminder.|22:30", "🎒|Pack your bag for tomorrow.|21:15", "🔌|Charge your phone.|22:00",
            "🗓️|Look at tomorrow's plans together.|21:45")

    fun enabled(nudge: Item) = nudge.data["enabled"] == null || nudge.flag("enabled")

    fun occurs(nudge: Item, day: LocalDate): Boolean {
        val start = nudge.date() ?: return false
        if (day.isBefore(start)) return false
        val gap = day.toEpochDay() - start.toEpochDay()
        return when (nudge.text("repeat")) {
            "daily" -> true
            "weekdays" -> day.dayOfWeek.value <= 5
            "weekends" -> day.dayOfWeek.value >= 6
            "weekly" -> gap % 7 == 0L
            "days" -> day.dayOfWeek.value.toString() in nudge.text("days").split(',')
            "interval" -> gap % maxOf(nudge.long("every"), 1) == 0L
            else -> gap == 0L
        }
    }

    fun isFor(nudge: Item, slot: Int) = nudge.long("to").toInt().let { it == 0 || it == slot }

    fun logId(nudgeId: String, day: LocalDate, slot: Int) = stableId("nudgelog", nudgeId, day, slot)

    fun zone(nudge: Item): ZoneId = runCatching { ZoneId.of(nudge.text("tz")) }.getOrDefault(ZoneId.systemDefault())

    enum class State(val label: String) { UPCOMING("Upcoming"), DUE("Waiting"), SNOOZED("Snoozed"), DONE("Done ✓"), MISSED("Missed"), OFF("Paused") }

    /** One reminder on one day for one person. */
    data class Occurrence(val nudge: Item, val day: LocalDate, val slot: Int, val at: ZonedDateTime, val state: State, val delivered: Boolean, val snoozes: Long)

    private const val MISSED_AFTER_HOURS = 3L

    fun occurrence(items: List<Item>, nudge: Item, day: LocalDate, slot: Int, now: Instant): Occurrence {
        val log = items.firstOrNull { it.id == logId(nudge.id, day, slot) && !it.deleted }
        val planned = day.atTime(safeTime(nudge.text("time"))).atZone(zone(nudge))
        val snoozed = log?.long("snoozeUntil")?.takeIf { it > 0 }
        val at = if (snoozed != null) Instant.ofEpochMilli(snoozed).atZone(planned.zone) else planned
        val state = when {
            log?.flag("done") == true -> State.DONE
            !enabled(nudge) -> State.OFF
            at.toInstant().isAfter(now) -> if (snoozed != null) State.SNOOZED else State.UPCOMING
            at.toInstant().plusSeconds(MISSED_AFTER_HOURS * 3600).isBefore(now) -> State.MISSED
            else -> State.DUE
        }
        return Occurrence(nudge, day, slot, at, state, log?.flag("delivered") == true, log?.long("snoozes") ?: 0)
    }

    /** Occurrences between two days, for both partners, oldest first. */
    fun between(items: List<Item>, from: LocalDate, to: LocalDate, now: Instant): List<Occurrence> {
        val result = mutableListOf<Occurrence>()
        items.live("nudge").forEach { nudge ->
            val slots = if (nudge.long("to") == 0L) listOf(1, 2) else listOf(nudge.long("to").toInt())
            var day = from
            while (!day.isAfter(to)) {
                if (occurs(nudge, day)) {
                    slots.forEach { slot ->
                        val found = occurrence(items, nudge, day, slot, now)
                        val created = runCatching { Instant.parse(nudge.createdAt) }.getOrNull()
                        // Times earlier than the reminder itself were never due.
                        if (found.state == State.DONE || created == null || !found.at.toInstant().plusSeconds(120).isBefore(created)) result += found
                    }
                }
                day = day.plusDays(1)
            }
        }
        return result.sortedBy { it.at.toInstant() }
    }

    private fun log(items: List<Item>, nudgeId: String, day: LocalDate, slot: Int, vararg fields: Pair<String, Any?>): List<Write> {
        if (items.none { it.id == nudgeId && it.kind == "nudge" && !it.deleted }) return emptyList()
        return listOf(Write("nudgelog", logId(nudgeId, day, slot), patchOf("nudge" to nudgeId, "date" to day.toString(), "slot" to slot, *fields), deleted = false))
    }

    private fun existing(items: List<Item>, nudgeId: String, day: LocalDate, slot: Int) = items.firstOrNull { it.id == logId(nudgeId, day, slot) }

    fun done(items: List<Item>, nudgeId: String, day: LocalDate, slot: Int, nowMillis: Long): List<Write> =
        if (existing(items, nudgeId, day, slot)?.flag("done") == true) emptyList()
        else log(items, nudgeId, day, slot, "done" to true, "doneAt" to nowMillis, "snoozeUntil" to 0)

    fun snooze(items: List<Item>, nudgeId: String, day: LocalDate, slot: Int, minutes: Int, nowMillis: Long): List<Write> {
        val old = existing(items, nudgeId, day, slot)
        if (old?.flag("done") == true) return emptyList()
        return log(items, nudgeId, day, slot, "snoozeUntil" to nowMillis + minutes * 60_000L, "snoozes" to (old?.long("snoozes") ?: 0) + 1)
    }

    fun delivered(items: List<Item>, nudgeId: String, day: LocalDate, slot: Int): List<Write> =
        if (existing(items, nudgeId, day, slot)?.flag("delivered") == true) emptyList()
        else log(items, nudgeId, day, slot, "delivered" to true)
}
