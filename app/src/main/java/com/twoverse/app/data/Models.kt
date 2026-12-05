package com.twoverse.app.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Mirrors the JSON returned by the get_snapshot() database function. */
@Serializable
data class Snapshot(
    @SerialName("user_id") val userId: String,
    val couple: Couple? = null,
    val members: List<Member> = emptyList(),
    val activity: List<Activity> = emptyList(),
) {
    val isPaired: Boolean get() = couple != null && members.size == 2
    val me: Member? get() = members.firstOrNull { it.userId == userId }
    val partner: Member? get() = members.firstOrNull { it.userId != userId }
}

@Serializable
data class Couple(val id: String, val name: String)

@Serializable
data class Member(
    @SerialName("user_id") val userId: String,
    @SerialName("display_name") val displayName: String,
    val slot: Int,
    /** The account's own name; [displayName] is the shared nickname when one is set. */
    @SerialName("account_name") val accountName: String = "",
    val nickname: String = "",
)

@Serializable
data class Activity(
    val id: Long,
    /** Stable across backup and restore; used to merge without duplicates. */
    val key: String,
    @SerialName("actor_id") val actorId: String? = null,
    @SerialName("actor_name") val actorName: String? = null,
    val summary: String,
    @SerialName("created_at") val createdAt: String,
    val restored: Boolean = false,
)

@Serializable
data class Invite(
    val code: String,
    @SerialName("expires_at") val expiresAt: String,
)

enum class RedeemResult(val wire: String, val message: String?) {
    JOINED("joined", null),
    INVALID("invalid", "That code is wrong, already used or expired."),
    OWN_CODE("own_code", "That is your own code. Share it with your partner."),
    ALREADY_PAIRED("already_paired", "This account is already linked to a partner."),
    COUPLE_FULL("couple_full", "That world already has two people."),
    RATE_LIMITED("rate_limited", "Too many wrong codes. Wait 15 minutes and try again.");

    companion object {
        fun fromWire(value: String): RedeemResult = entries.firstOrNull { it.wire == value } ?: INVALID
    }
}

enum class SessionState { LOADING, SIGNED_OUT, SIGNED_IN, OFFLINE }

enum class SignUpResult { SIGNED_IN, CONFIRM_EMAIL }
