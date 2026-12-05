package com.twoverse.app.domain

/** The ways a phone found to be reached, counted by type. Addresses are never kept. */
data class Candidates(val direct: Int = 0, val stun: Int = 0, val relay: Int = 0) {
    override fun toString() = "local=$direct internet=$stun relay=$relay"
}

object Ice {
    private val type = Regex("""^a=candidate:.* typ (host|srflx|prflx|relay)\b""", RegexOption.MULTILINE)

    fun count(sdp: String): Candidates {
        val found = type.findAll(sdp).map { it.groupValues[1] }.toList()
        return Candidates(
            direct = found.count { it == "host" },
            stun = found.count { it == "srflx" || it == "prflx" },
            relay = found.count { it == "relay" },
        )
    }

    /** Accepts one or several relay addresses separated by commas, spaces or new lines. */
    fun relayUrls(text: String): List<String> =
        text.split(',', ' ', '\n', '\r', ';').map { it.trim() }
            .filter { it.startsWith("turn:") || it.startsWith("turns:") }.distinct()

    fun verdict(found: Candidates, relayConfigured: Boolean): String = when {
        found.relay > 0 -> "✅ The relay works. Calls should connect on any network."
        relayConfigured -> "❌ A relay is set but did not answer. Check its address, user name and password."
        found.stun > 0 -> "⚠️ No relay is set. Calls may work on some networks (often two phones on one Wi-Fi) and fail on others, especially mobile data."
        found.direct > 0 -> "❌ This network blocks the connection server. Calls beyond the same Wi-Fi will fail without a relay."
        else -> "❌ No network path found. Check the internet connection."
    }

    fun failure(mine: Candidates, theirs: Candidates): String =
        if (mine.relay == 0 && theirs.relay == 0) {
            "Could not connect: no direct path between these two networks. A call relay is needed (Chat → Calls → Connection check)."
        } else {
            "Could not connect, even with a relay. Run Chat → Calls → Connection check on both phones."
        }
}
