package com.twoverse.app.domain

import com.twoverse.app.data.sync.Item

/** Shared call history. Both phones write to one record per call, keyed by the call id. */
object Calls {
    const val ANSWERED = "answered"
    const val MISSED = "missed"
    const val DECLINED = "declined"
    const val BUSY = "busy"
    const val FAILED = "failed"
    /** One of two calls placed at the same moment; the other one carries on. */
    const val MERGED = "merged"

    fun history(items: List<Item>): List<Item> =
        items.live("call").filter { it.text("outcome") != MERGED }.sortedByDescending { it.long("at") }

    fun isOutgoing(call: Item, mySlot: Int) = call.long("from") == mySlot.toLong()

    /** An incoming call that I never answered. */
    fun isMissed(call: Item, mySlot: Int) =
        !isOutgoing(call, mySlot) && call.text("outcome").let { it == MISSED || it == BUSY || it == FAILED }

    /** One side saying "not answered" must never erase the other side's connected call. */
    fun mayRecord(existing: Item?, outcome: String) =
        existing?.text("outcome") != ANSWERED || outcome == ANSWERED

    fun label(call: Item, mySlot: Int): String {
        val outgoing = isOutgoing(call, mySlot)
        return when (call.text("outcome")) {
            ANSWERED -> if (outgoing) "Outgoing" else "Incoming"
            MISSED -> if (outgoing) "No answer" else "Missed"
            DECLINED -> if (outgoing) "Declined" else "You declined"
            BUSY -> if (outgoing) "Busy" else "Missed"
            FAILED -> "Could not connect"
            else -> "Not completed"
        }
    }

    fun duration(seconds: Long): String {
        val safe = seconds.coerceAtLeast(0)
        val minutes = "%02d:%02d".format(safe / 60 % 60, safe % 60)
        return if (safe >= 3600) "${safe / 3600}:$minutes" else minutes
    }
}
