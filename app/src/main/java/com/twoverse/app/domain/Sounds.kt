package com.twoverse.app.domain

import kotlinx.serialization.Serializable

/**
 * One kind of alert with its own sound. [id] is also the notification type and,
 * until the sound is first changed, the Android channel id.
 */
enum class SoundCategory(
    val id: String,
    val label: String,
    val ringtone: Boolean = false,
    /** Android shows these on top of the screen. */
    val loud: Boolean = false,
    /** Shown under the name, to say what is not obvious. */
    val note: String = "",
) {
    VOICE_CALL("call", "Incoming voice calls", ringtone = true, loud = true),
    VIDEO_CALL("call_video", "Incoming video calls", ringtone = true, loud = true),
    MESSAGE("message", "Chat messages", loud = true),
    PARTNER("love", "Partner messages", loud = true, note = "Love notes and your partner's love reminders"),
    MISSED_CALL("missed", "Missed calls", loud = true),
    REMINDER("reminder", "Reminders", loud = true, note = "Tasks, events, bills and urgent notes"),
    GAME_INVITE("game_invite", "Game invitations", loud = true, note = "For DuoVerse, which is not in the app yet"),
    MISSION_INVITE("mission_invite", "Mission invitations", loud = true, note = "For DuoVerse, which is not in the app yet"),
    ACHIEVEMENT("achievement", "Game achievements", note = "For DuoVerse, which is not in the app yet"),
    EXPENSE("expense", "Expenses and budgets"),
    GOAL("goal", "Goal progress"),
    TASK("task", "Tasks"),
    EVENT("event", "Events"),
    MEMORY("memory", "New memories"),
    PINNED("pinned", "Pinned messages"),
    OTHER("other", "Other app notifications");

    val defaults: SoundChoice get() = SoundChoice(vibrate = ringtone)

    companion object {
        fun of(id: String): SoundCategory = entries.firstOrNull { it.id == id } ?: OTHER

        /** The category a server notice belongs to. Both kinds of call arrive with the type "call". */
        fun forNotice(type: String, body: String): SoundCategory =
            if (type == VOICE_CALL.id && body.contains("video", ignoreCase = true)) VIDEO_CALL else of(type)
    }
}

/** Which sound plays, stored as text: "default", "app:name", "file:id" or "system:uri". */
sealed interface SoundRef {
    /** Whatever the phone itself uses for ringtones or notifications. */
    data object Default : SoundRef
    data class Bundled(val name: String) : SoundRef
    data class Imported(val id: String) : SoundRef
    data class Phone(val uri: String) : SoundRef

    val text: String
        get() = when (this) {
            Default -> "default"
            is Bundled -> "app:$name"
            is Imported -> "file:$id"
            is Phone -> "system:$uri"
        }

    companion object {
        fun parse(text: String): SoundRef {
            val value = text.substringAfter(':', "")
            return when {
                value.isEmpty() -> Default
                text.startsWith("app:") -> if (BundledSound.entries.any { it.resource == value }) Bundled(value) else Default
                text.startsWith("file:") -> if (ImportedSound.isId(value)) Imported(value) else Default
                // Only Android's own media addresses; a synchronised document cannot point elsewhere.
                text.startsWith("system:") -> if (value.startsWith("content://media/") || value.startsWith("content://settings/")) Phone(value) else Default
                else -> Default
            }
        }
    }
}

/** The tones shipped with Amoria. [resource] is the file name under res/raw. */
enum class BundledSound(val resource: String, val label: String, val ringtone: Boolean) {
    RING_ROYAL("ring_royal", "Royal Arpeggio", true),
    RING_HARP("ring_harp", "Golden Harp", true),
    RING_CLASSIC("ring_classic", "Soft Classic", true),
    RING_DUOVERSE("ring_duoverse", "DuoVerse Theme", true),
    CHIME("tone_chime", "Chime", false),
    DROP("tone_drop", "Water Drop", false),
    HEART("tone_heart", "Heartbeat", false),
    BELL("tone_bell", "Temple Bell", false),
    POP("tone_pop", "Pop", false),
    SPARKLE("tone_sparkle", "Sparkle", false),
    QUEST("tone_quest", "Quest Call", false),
    VICTORY("tone_victory", "Victory", false),
}

@Serializable
data class SoundChoice(
    val sound: String = "default",
    val soundOn: Boolean = true,
    val vibrate: Boolean = false,
    /** The account's choice is a file or phone sound that only another phone has. */
    val elsewhere: Boolean = false,
)

/** One account's sound choices. Only categories that were changed are stored. */
@Serializable
data class SoundPrefs(
    val choices: Map<String, SoundChoice> = emptyMap(),
    /** Loudness of ringing and previews inside Amoria, relative to the phone's ring volume. */
    val ringVolume: Float = 1f,
    val updatedAt: Long = 0,
) {
    fun choice(category: SoundCategory): SoundChoice = choices[category.id] ?: category.defaults

    fun with(category: SoundCategory, choice: SoundChoice): SoundPrefs = copy(
        choices = if (choice == category.defaults) choices - category.id else choices + (category.id to choice),
    )

    /** After an imported sound is deleted, everything that used it returns to the default. */
    fun without(imported: String): SoundPrefs {
        val gone = SoundRef.Imported(imported).text
        return SoundCategory.entries.fold(this) { prefs, category ->
            val current = prefs.choice(category)
            if (current.sound == gone) prefs.with(category, current.copy(sound = "default")) else prefs
        }
    }

    /**
     * What is copied to the account. Imported files and the phone's own sounds exist
     * only on one phone, so they travel as [DEVICE_ONLY].
     */
    fun portable(): SoundPrefs = copy(
        choices = choices.mapValues { (_, choice) ->
            val local = SoundRef.parse(choice.sound).let { it is SoundRef.Imported || it is SoundRef.Phone }
            if (local || choice.elsewhere) choice.copy(sound = DEVICE_ONLY, elsewhere = false) else choice
        },
    )

    /** Applies the account's copy to this phone, keeping this phone's own sound where the copy has none. */
    fun accepting(saved: SoundPrefs): SoundPrefs = saved.copy(
        choices = saved.choices.mapValues { (id, choice) ->
            if (choice.sound == DEVICE_ONLY) choice.copy(sound = choices[id]?.sound ?: "default", elsewhere = true) else choice
        },
    )

    companion object {
        const val DEVICE_ONLY = "device"
    }
}

/** An audio file the user chose, copied into Amoria's own storage. */
@Serializable
data class ImportedSound(val id: String, val name: String, val extension: String) {
    val fileName: String get() = "$id.$extension"

    companion object {
        const val MAX_BYTES = 10L * 1024 * 1024
        val extensions = listOf("mp3", "m4a", "aac", "wav", "ogg", "opus", "flac")
        private val idPattern = Regex("[0-9a-f-]{36}")
        private val filePattern = Regex("[0-9a-f-]{36}\\.(${extensions.joinToString("|")})")

        fun isId(value: String) = idPattern.matches(value)
        fun isFileName(value: String) = filePattern.matches(value)

        /** The extension to store a picked file under, from its name or else its type; null if unsupported. */
        fun extensionFor(name: String, mime: String): String? {
            val fromName = name.substringAfterLast('.', "").lowercase()
            if (fromName in extensions) return fromName
            return when (mime.lowercase()) {
                "audio/mpeg", "audio/mp3" -> "mp3"
                "audio/mp4", "audio/m4a", "audio/x-m4a" -> "m4a"
                "audio/aac" -> "aac"
                "audio/wav", "audio/x-wav", "audio/wave" -> "wav"
                "audio/ogg", "application/ogg" -> "ogg"
                "audio/opus" -> "opus"
                "audio/flac", "audio/x-flac" -> "flac"
                else -> null
            }
        }

        fun title(name: String): String = name.substringBeforeLast('.').trim().take(60).ifEmpty { "My sound" }
    }
}

/** What an Android channel must be set to. A channel cannot be edited, so a change means a new one. */
object ChannelPlan {
    fun signature(choice: SoundChoice): String =
        "${if (choice.soundOn) choice.sound else "off"}|${choice.vibrate}"

    fun id(category: SoundCategory, revision: Int): String =
        if (revision == 0) category.id else "${category.id}.$revision"

    /**
     * The revision to use. [applied] is the signature of the current channel, or null
     * before Amoria managed it; a channel from an older version is kept while the choice
     * is still the default, with whatever the user set for it in Android.
     */
    fun revision(category: SoundCategory, current: Int, applied: String?, wanted: String): Int = when {
        applied == wanted -> current
        applied == null && wanted == signature(category.defaults) -> current
        else -> current + 1
    }
}
