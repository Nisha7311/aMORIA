package com.twoverse.app.domain

import com.twoverse.app.data.sync.Item
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.util.UUID

private fun JsonObject.primitive(key: String) = this[key] as? JsonPrimitive
fun Item.text(key: String): String = data.primitive(key)?.contentOrNull.orEmpty()
fun Item.long(key: String): Long = data.primitive(key)?.longOrNull ?: 0L
fun Item.flag(key: String): Boolean = data.primitive(key)?.booleanOrNull ?: false
fun Item.date(key: String = "date"): LocalDate? = runCatching { LocalDate.parse(text(key)) }.getOrNull()
fun Item.file(): SharedFile? = (data["file"] as? JsonObject)?.let { f ->
    val id = f.primitive("id")?.contentOrNull ?: return null
    SharedFile(
        id,
        f.primitive("name")?.contentOrNull ?: "file",
        f.primitive("mime")?.contentOrNull ?: "application/octet-stream",
        f.primitive("size")?.longOrNull ?: 0,
    )
}

data class SharedFile(val id: String, val name: String, val mime: String, val size: Long) {
    fun toJson() = patchOf("id" to id, "name" to name, "mime" to mime, "size" to size)
}

fun patchOf(vararg pairs: Pair<String, Any?>): JsonObject = JsonObject(
    pairs.associate { (key, value) ->
        key to when (value) {
            null -> JsonNull
            is JsonElement -> value
            is Number -> JsonPrimitive(value)
            is Boolean -> JsonPrimitive(value)
            else -> JsonPrimitive(value.toString())
        }
    },
)

fun newId(): String = UUID.randomUUID().toString()

/** The same inputs give the same id, so both phones address one record. */
fun stableId(vararg parts: Any): String = UUID.nameUUIDFromBytes(parts.joinToString(":").toByteArray()).toString()

fun List<Item>.live(kind: String): List<Item> = filter { it.kind == kind && !it.deleted }

object Money {
    private val MAX = BigDecimal("999999999999")

    /** Parses typed money into hundredths; null if not a positive amount. */
    fun parse(input: String): Long? {
        val value = input.trim().replace(",", "").toBigDecimalOrNull() ?: return null
        if (value.signum() <= 0 || value > MAX) return null
        return value.setScale(2, RoundingMode.HALF_UP).movePointRight(2).toLong().takeIf { it > 0 }
    }

    fun plain(minor: Long): String = BigDecimal.valueOf(minor, 2).toPlainString()

    fun format(minor: Long, symbol: String = "₹"): String {
        val sign = if (minor < 0) "-" else ""
        val absolute = Math.abs(minor)
        return "$sign$symbol${"%,d".format(absolute / 100)}.${"%02d".format(absolute % 100)}"
    }

    val expenseCategories = listOf("Groceries", "Rent", "Bills", "Food", "Travel", "Health", "Shopping", "Fun", "Other")
    val incomeCategories = listOf("Salary", "Business", "Interest", "Gift", "Other")

    fun categories(items: List<Item>, type: String): List<String> =
        ((if (type == "income") incomeCategories else expenseCategories) +
            items.live("category").filter { it.text("type") == type }.map { it.text("name") }).distinct()

    data class Summary(val income: Long, val expense: Long, val byCategory: List<Pair<String, Long>>) {
        val balance get() = income - expense
    }

    fun month(items: List<Item>, month: YearMonth): List<Item> =
        items.live("txn").filter { it.date()?.let(YearMonth::from) == month }
            .sortedWith(compareByDescending<Item> { it.text("date") }.thenByDescending { it.createdAt })

    fun summary(transactions: List<Item>): Summary {
        val expenses = transactions.filter { it.text("type") == "expense" }
        return Summary(
            transactions.filter { it.text("type") == "income" }.sumOf { it.long("amount") },
            expenses.sumOf { it.long("amount") },
            expenses.groupBy { it.text("category") }
                .map { (name, list) -> name to list.sumOf { it.long("amount") } }
                .sortedByDescending { it.second },
        )
    }

    data class BudgetStatus(val item: Item, val category: String, val limit: Long, val spent: Long) {
        val over get() = spent > limit
        val near get() = !over && spent * 10 >= limit * 8
    }

    /** Budgets repeat monthly. The category "All" covers every expense. */
    fun budgets(items: List<Item>, month: YearMonth): List<BudgetStatus> {
        val summary = summary(month(items, month))
        return items.live("budget").map { budget ->
            val category = budget.text("category")
            val spent = if (category == "All") summary.expense
            else summary.byCategory.firstOrNull { it.first == category }?.second ?: 0
            BudgetStatus(budget, category, budget.long("amount"), spent)
        }
    }

    fun csv(transactions: List<Item>): String {
        fun cell(value: String): String {
            // A leading formula character would be executed by spreadsheet programs.
            val safe = if (value.firstOrNull() in listOf('=', '+', '-', '@')) "'$value" else value
            return "\"" + safe.replace("\"", "\"\"") + "\""
        }
        return buildString {
            appendLine("date,type,category,amount,method,shared,note")
            transactions.forEach {
                appendLine(
                    listOf(
                        it.text("date"), it.text("type"), it.text("category"), plain(it.long("amount")),
                        it.text("method"), if (it.long("owner") == 0L) "shared" else "individual", it.text("note"),
                    ).joinToString(",", transform = ::cell),
                )
            }
        }
    }
}

object Plans {
    val yearly = setOf("anniversary", "birthday")

    /** The next date an event happens on or after [today]; null once a one-off has passed. */
    fun nextDate(event: Item, today: LocalDate): LocalDate? {
        val start = event.date() ?: return null
        if (event.text("type") in yearly) {
            if (!start.isBefore(today)) return start
            val thisYear = start.withYear(today.year)
            return if (thisYear.isBefore(today)) start.withYear(today.year + 1) else thisYear
        }
        val end = event.date("end") ?: start
        return if (end.isBefore(today)) null else maxOf(start, today)
    }

    fun occursOn(event: Item, day: LocalDate): Boolean {
        val start = event.date() ?: return false
        if (event.text("type") in yearly) {
            return !day.isBefore(start) && start.withYear(day.year) == day
        }
        val end = event.date("end") ?: start
        return !day.isBefore(start) && !day.isAfter(end)
    }

    fun upcoming(items: List<Item>, today: LocalDate): List<Pair<Item, LocalDate>> =
        items.live("event").filterNot { it.flag("done") }
            .mapNotNull { event -> nextDate(event, today)?.let { event to it } }
            .sortedBy { it.second.toString() + it.first.text("time") }

    fun completed(items: List<Item>, today: LocalDate): List<Item> =
        items.live("event").filter { it.flag("done") || nextDate(it, today) == null }
            .sortedByDescending { it.text("date") }

    fun openTasks(items: List<Item>): List<Item> = items.live("task").filterNot { it.flag("done") }
        .sortedWith(compareBy<Item> { it.text("date").ifEmpty { "9999" } }.thenByDescending { it.long("priority") })

    fun isOverdue(task: Item, now: LocalDateTime): Boolean {
        if (task.flag("done")) return false
        val day = task.date() ?: return false
        val time = runCatching { LocalTime.parse(task.text("time")) }.getOrNull()
        return if (time == null) day.isBefore(now.toLocalDate()) else day.atTime(time).isBefore(now)
    }

    /** When an event next starts, for countdowns. */
    fun startOf(event: Item, day: LocalDate): LocalDateTime =
        day.atTime(runCatching { LocalTime.parse(event.text("time")) }.getOrDefault(LocalTime.MIDNIGHT))

    fun saved(items: List<Item>, goalId: String): Long =
        items.live("progress").filter { it.text("goal") == goalId }.sumOf { it.long("amount") }

    /** 0..100. Amount goals use money saved; milestone goals use ticked steps. */
    fun percent(items: List<Item>, goal: Item): Int {
        if (goal.flag("done")) return 100
        val target = goal.long("amount")
        if (target > 0) return (saved(items, goal.id) * 100 / target).coerceIn(0, 100).toInt()
        val steps = items.live("check").filter { it.text("parent") == goal.id }
        return if (steps.isEmpty()) 0 else steps.count { it.flag("done") } * 100 / steps.size
    }

    data class Alarm(val key: String, val at: Long, val type: String, val title: String, val body: String, val target: String)

    /** Reminders this phone should ring, computed from shared data so they work offline. */
    fun alarms(items: List<Item>, mySlot: Int, now: Instant, zone: ZoneId): List<Alarm> {
        val today = LocalDateTime.ofInstant(now, zone).toLocalDate()
        fun millis(day: LocalDate, time: String): Long {
            val at = runCatching { LocalTime.parse(time) }.getOrDefault(LocalTime.of(9, 0))
            return day.atTime(at).atZone(zone).toInstant().toEpochMilli()
        }
        val tasks = openTasks(items)
            .filter { it.long("assignee") == 0L || it.long("assignee") == mySlot.toLong() }
            .mapNotNull { task ->
                val day = task.date() ?: return@mapNotNull null
                Alarm(
                    "${task.id}:$day", millis(day, task.text("time")),
                    if (task.flag("reminder")) "reminder" else "task",
                    if (task.flag("reminder")) "Reminder" else "Task due",
                    task.text("title"), "tasks",
                )
            }
        val events = upcoming(items, today).mapNotNull { (event, day) ->
            val before = event.data["remind"]?.let { event.long("remind") } ?: return@mapNotNull null
            if (before < 0) return@mapNotNull null
            Alarm(
                "${event.id}:$day", millis(day, event.text("time")) - before * 60_000,
                "event", "Coming up", "${event.text("title")} · $day ${event.text("time")}".trim(), "plans",
            )
        }
        return (tasks + events).filter { it.at > now.toEpochMilli() }.sortedBy { it.at }.take(100)
    }
}

object Chat {
    val styles = listOf(
        "love" to "❤️ Love message",
        "reminder" to "🔔 Important reminder",
        "funny" to "😂 Funny surprise",
        "urgent" to "🚨 Urgent message",
        "surprise" to "🎁 Special surprise",
    )
    val quick = listOf("❤️ Miss you", "📞 Call me", "🥰 Hug me", "🍫 Want chocolate", "🎁 Surprise me")
    val reactions = listOf("❤️", "😂", "🥰", "😢", "😮", "👍")
    val emojis = ("😀 😂 🤣 😊 😍 🥰 😘 😜 🤗 🤔 😴 😢 😭 😡 😮 🥳 😎 🙈 👍 👏 🙏 💪 👀 💋 " +
        "❤️ 💕 💖 💜 💙 💔 ✨ 🔥 🎉 🎁 🌹 🌙 ⭐ 🍫 🍕 ☕ 🎂 🏠 ✈️ 📞 📍 💰").split(" ")
    val stickers = listOf(
        "🤗💞", "😘❤️", "👩‍❤️‍👨", "💑", "🥺👉👈", "🌹💌", "☔💕", "🍫🥰",
        "🌙😴", "☀️😊", "🎂🎉", "🍕🤤", "☕💜", "🐻🤗", "🦄✨", "🏰💖",
    )

    fun messages(items: List<Item>): List<Item> =
        items.filter { it.kind == "message" }.sortedBy { it.long("at") }

    fun search(items: List<Item>, query: String): List<Item> {
        val needle = query.trim()
        return messages(items).filter { !it.deleted }.filter {
            it.text("text").contains(needle, ignoreCase = true) ||
                it.file()?.name?.contains(needle, ignoreCase = true) == true
        }
    }

    /** Highest revision of the partner's messages: what a receipt should acknowledge. */
    fun latestFrom(items: List<Item>, slot: Int): Long =
        items.filter { it.kind == "message" && it.slot != slot }.maxOfOrNull { it.createdRev } ?: 0

    fun receipt(items: List<Item>, coupleId: String, slot: Int): Item? {
        val id = stableId("receipt", coupleId, slot)
        return items.firstOrNull { it.id == id }
    }

    enum class Status { WAITING, SENT, DELIVERED, READ }

    fun status(message: Item, pending: Boolean, partnerReceipt: Item?): Status = when {
        message.createdRev == 0L -> Status.WAITING
        pending && message.flag("edited") -> Status.WAITING
        (partnerReceipt?.long("read") ?: 0) >= message.createdRev -> Status.READ
        (partnerReceipt?.long("delivered") ?: 0) >= message.createdRev -> Status.DELIVERED
        else -> Status.SENT
    }

    fun unread(items: List<Item>, coupleId: String, slot: Int): Int {
        val mine = receipt(items, coupleId, slot)
        val read = maxOf(mine?.long("read") ?: 0, mine?.long("seen") ?: 0)
        return items.count { it.kind == "message" && !it.deleted && it.slot != slot && it.createdRev > read }
    }
}
