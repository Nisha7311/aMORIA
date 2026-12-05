package com.twoverse.app.domain

import com.twoverse.app.data.sync.Item
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * The text a reminder notification carries so its buttons know exactly what they act
 * on. The server and this phone build the same text, so one reminder shows once.
 */
sealed interface Target {
    data class Pay(val bill: String, val cycle: String, val date: LocalDate) : Target
    data class Nudge(val id: String, val date: LocalDate, val slot: Int, val snoozes: Long) : Target

    companion object {
        private val uuid = Regex("[0-9a-fA-F-]{36}")
        private val cycle = Regex("""\d{4}(-\d{2}|-W\d{2})?""")

        fun parse(text: String): Target? = runCatching {
            val parts = text.split('|')
            when {
                parts.size == 4 && parts[0] == "pay" && uuid.matches(parts[1]) && cycle.matches(parts[2]) ->
                    Pay(parts[1], parts[2], LocalDate.parse(parts[3]))
                parts.size == 5 && parts[0] == "nudge" && uuid.matches(parts[1]) ->
                    Nudge(parts[1], LocalDate.parse(parts[2]), parts[3].toInt().also { require(it in 1..2) }, parts[4].toLong())
                else -> null
            }
        }.getOrNull()

        fun text(target: Target) = when (target) {
            is Pay -> "pay|${target.bill}|${target.cycle}|${target.date}"
            is Nudge -> "nudge|${target.id}|${target.date}|${target.slot}|${target.snoozes}"
        }

        /** False once the thing has been paid, done, paused, deleted or moved: do not ring. */
        fun stillWanted(items: List<Item>, target: Target, now: Instant, zone: ZoneId): Boolean = when (target) {
            is Pay -> {
                val bill = items.firstOrNull { it.id == target.bill && !it.deleted }
                val state = items.firstOrNull { it.id == Bills.cycleId(target.bill, target.cycle) && !it.deleted }
                val moved = state?.date("snoozedTo")
                bill != null && Bills.enabled(bill) && (moved == null || moved == target.date) &&
                    items.none { it.id == Bills.paymentId(target.bill, target.cycle) && !it.deleted }
            }
            is Nudge -> {
                val nudge = items.firstOrNull { it.id == target.id && !it.deleted }
                if (nudge == null || !Nudges.enabled(nudge)) false
                else {
                    val found = Nudges.occurrence(items, nudge, target.date, target.slot, now)
                    // A phone that was offline still gets it, but not half a day late.
                    found.state != Nudges.State.DONE && found.state != Nudges.State.SNOOZED && found.snoozes == target.snoozes &&
                        found.at.toInstant().isAfter(now.minusSeconds(12 * 3600))
                }
            }
        }
    }
}

data class DueAlarm(val at: Long, val title: String, val body: String, val target: Target)

/** Reminder and bill alarms this phone should ring in the coming week. */
object DueAlarms {
    fun upcoming(items: List<Item>, mySlot: Int, now: Instant, zone: ZoneId, nameOf: (Int) -> String, money: (Long) -> String): List<DueAlarm> {
        val today = now.atZone(zone).toLocalDate()
        val nudges = Nudges.between(items, today.minusDays(1), today.plusDays(7), now)
            .filter { it.slot == mySlot && (it.state == Nudges.State.UPCOMING || it.state == Nudges.State.SNOOZED) }
            .map {
                DueAlarm(
                    it.at.toInstant().toEpochMilli(), nameOf(it.nudge.slot),
                    "${it.nudge.text("emoji")} ${it.nudge.text("message")}".trim(),
                    Target.Nudge(it.nudge.id, it.day, mySlot, it.snoozes),
                )
            }
        val bills = Bills.list(items).filter(Bills::enabled).flatMap { bill ->
            val open = Bills.open(items, bill, today) ?: return@flatMap emptyList()
            if (open.payment != null) return@flatMap emptyList()
            val date = open.snoozedTo ?: open.due
            val at = date.atTime(safeTime(bill.text("time"))).atZone(Nudges.zone(bill)).toInstant()
            if (!at.isAfter(now) || date.isAfter(today.plusDays(40))) emptyList()
            else listOf(
                DueAlarm(
                    at.toEpochMilli(), "Payment Reminder",
                    "${bill.text("name")} – ${money(bill.long("amount"))} is due. Have you completed this payment?",
                    Target.Pay(bill.id, open.key, date),
                ),
            )
        }
        return (nudges + bills).sortedBy { it.at }.take(120)
    }
}
