package com.jia.academy.app.assessment

import android.content.Context
import java.security.MessageDigest

data class CachedStudyPlanPayload(val json: String, val savedAtMillis: Long)

class StudyPlanCacheStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        "jia_study_plan_cache", Context.MODE_PRIVATE
    )

    fun save(userId: String?, json: String, savedAtMillis: Long = System.currentTimeMillis()) {
        val key = keyFor(userId) ?: return
        preferences.edit()
            .putString("payload_$key", json)
            .putLong("saved_at_$key", savedAtMillis)
            .apply()
    }

    fun load(userId: String?): CachedStudyPlanPayload? {
        val key = keyFor(userId) ?: return null
        val json = preferences.getString("payload_$key", null) ?: return null
        val savedAt = preferences.getLong("saved_at_$key", 0L)
        if (savedAt <= 0L) return null
        return CachedStudyPlanPayload(json, savedAt)
    }

    private fun keyFor(userId: String?): String? {
        val normalized = userId?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return MessageDigest.getInstance("SHA-256")
            .digest(normalized.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }
}
