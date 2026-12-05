package com.twoverse.app.domain

/** Input rules. The database enforces the same limits; these give instant feedback. */
object Rules {
    const val INVITE_LENGTH = 10
    private const val INVITE_PREFIX = "twoverse://invite/"
    private val inviteCode = Regex("[A-HJ-NP-Z2-9]{$INVITE_LENGTH}")
    private val email = Regex("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")

    fun emailError(value: String): String? =
        if (email.matches(value.trim())) null else "Enter a valid email address."

    fun passwordError(value: String): String? =
        if (value.length >= 8) null else "Password needs at least 8 characters."

    fun displayNameError(value: String): String? =
        if (value.any { it.isISOControl() }) "A name cannot contain line breaks or control characters." else
        if (value.trim().length in 1..40) null else "Enter a name of up to 40 characters."

    fun spaceNameError(value: String): String? =
        if (value.trim().length in 1..60) null else "Enter a world name of up to 60 characters."

    /** Accepts a typed code (any case, spaces or dashes) or a scanned invite link. */
    fun parseInvite(input: String): String? {
        val trimmed = input.trim()
        val body = if (trimmed.startsWith(INVITE_PREFIX, ignoreCase = true)) {
            trimmed.substring(INVITE_PREFIX.length)
        } else {
            trimmed
        }
        val code = body.filterNot { it == '-' || it.isWhitespace() }.uppercase()
        return code.takeIf(inviteCode::matches)
    }

    fun inviteLink(code: String): String = INVITE_PREFIX + code

    fun formatInvite(code: String): String = code.chunked(5).joinToString("-")
}
