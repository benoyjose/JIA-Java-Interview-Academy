package com.jia.academy.app.learning

import android.content.Context
import java.security.MessageDigest
import java.util.UUID

data class PendingCommitmentSession(
    val sessionId: String,
    val minutes: Int,
    val timezone: String
)

class PendingCommitmentSessionStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        "jia_pending_commitment_sessions", Context.MODE_PRIVATE
    )

    fun save(userId: String?, session: PendingCommitmentSession): Boolean {
        val key = keyFor(userId) ?: return false
        require(runCatching { UUID.fromString(session.sessionId) }.isSuccess)
        require(session.minutes in 1..240)
        require(session.timezone.isNotBlank())
        return preferences.edit()
            .putString("session_id_$key", session.sessionId)
            .putInt("minutes_$key", session.minutes)
            .putString("timezone_$key", session.timezone)
            .commit()
    }

    fun load(userId: String?): PendingCommitmentSession? {
        val key = keyFor(userId) ?: return null
        val id = preferences.getString("session_id_$key", null) ?: return null
        val minutes = preferences.getInt("minutes_$key", 0)
        val timezone = preferences.getString("timezone_$key", null) ?: return null
        if (minutes !in 1..240 || timezone.isBlank() ||
            runCatching { UUID.fromString(id) }.isFailure) return null
        return PendingCommitmentSession(id, minutes, timezone)
    }

    fun clear(userId: String?): Boolean {
        val key = keyFor(userId) ?: return false
        return preferences.edit()
            .remove("session_id_$key")
            .remove("minutes_$key")
            .remove("timezone_$key")
            .commit()
    }

    private fun keyFor(userId: String?): String? {
        val normalized = userId?.trim()?.takeIf(String::isNotEmpty) ?: return null
        return MessageDigest.getInstance("SHA-256")
            .digest(normalized.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }
}
