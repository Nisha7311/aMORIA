package com.twoverse.app.domain

import com.twoverse.app.data.Snapshot
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant

/** The portable "twoverse.backup" version 1 file. See docs/BACKUP.md. */
@Serializable
data class BackupFile(
    val format: String,
    val version: Int,
    @SerialName("exported_at") val exportedAt: String,
    val complete: Boolean,
    val couple: BackupCouple,
    val members: List<BackupMember> = emptyList(),
    val activity: List<BackupEntry>,
)

@Serializable
data class BackupCouple(val name: String)

@Serializable
data class BackupMember(@SerialName("display_name") val displayName: String, val slot: Int)

@Serializable
data class BackupEntry(
    val key: String,
    @SerialName("actor_name") val actorName: String? = null,
    val summary: String,
    @SerialName("created_at") val createdAt: String,
)

object Backups {
    const val FORMAT = "twoverse.backup"
    const val VERSION = 1
    const val MAX_BYTES = 20 * 1024 * 1024

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    /** Builds a file from what is on this phone. Marked incomplete: older history may be server-only. */
    fun fromDevice(snapshot: Snapshot, now: Instant = Instant.now()): String? {
        val couple = snapshot.couple ?: return null
        return json.encodeToString(
            BackupFile(
                format = FORMAT,
                version = VERSION,
                exportedAt = now.toString(),
                complete = false,
                couple = BackupCouple(couple.name),
                members = snapshot.members.map { BackupMember(it.displayName, it.slot) },
                activity = snapshot.activity.asReversed().map {
                    BackupEntry(it.key, it.actorName, it.summary, it.createdAt)
                },
            ),
        )
    }

    fun parse(text: String): BackupFile? = runCatching { json.decodeFromString<BackupFile>(text) }
        .getOrNull()
        ?.takeIf { it.format == FORMAT && it.version == VERSION }
}
