package com.twoverse.app.domain

import java.security.MessageDigest

/** What Amoria hands to the game. No password, token or account id leaves Amoria. */
object GameLink {
    /** Same alphabet and length as the game's room codes. */
    const val ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
    const val LENGTH = 6

    /**
     * The couple's shared room: the same on both phones, derived from the couple's id,
     * which only its two members can read.
     */
    fun room(coupleId: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest("duoverse-room:$coupleId".toByteArray())
        return (0 until LENGTH).joinToString("") { ALPHABET[(digest[it].toInt() and 0xff) % ALPHABET.length].toString() }
    }

    /** The game runs in a process of its own, which must not start Amoria's services. */
    fun isGameProcess(processName: String?): Boolean = processName?.endsWith(":game") == true
}
