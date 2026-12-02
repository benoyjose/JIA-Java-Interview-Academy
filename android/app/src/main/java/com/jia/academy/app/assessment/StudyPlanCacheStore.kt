package com.jia.academy.app.assessment

import android.content.Context
import java.security.MessageDigest

data class CachedStudyPlanPayload(val json: String, val savedAtMillis: Long)

class StudyPlanCacheStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        "jia_study_plan_cache", Context.MODE_PRIVATE
    )

    fun save(
        userId: String?,
        requestedMinutes: Int,
        json: String,
        savedAtMillis: Long = System.currentTimeMillis()
    ) {
        val key = keyFor(userId, requestedMinutes) ?: return
        preferences.edit()
            .putString("payload_$key", json)
            .putLong("saved_at_$key", savedAtMillis)
            .commit()
    }

    fun load(userId: String?, requestedMinutes: Int): CachedStudyPlanPayload? {
        val key = keyFor(userId, requestedMinutes) ?: return null
        val json = preferences.getString("payload_$key", null) ?: return null
        val savedAt = preferences.getLong("saved_at_$key", 0L)
        if (savedAt <= 0L) return null
        return CachedStudyPlanPayload(json, savedAt)
    }

    fun remove(userId: String?, requestedMinutes: Int) {
        val key = keyFor(userId, requestedMinutes) ?: return
        preferences.edit().remove("payload_$key").remove("saved_at_$key").apply()
    }

    private fun keyFor(userId: String?, requestedMinutes: Int): String? {
        val normalized = userId?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val accountHash = MessageDigest.getInstance("SHA-256")
            .digest(normalized.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
        return "$accountHash-${StudyPlanBudget.clampAvailableMinutes(requestedMinutes)}"
    }
}
