package com.jia.academy.app.learning

import android.content.Context
import com.jia.academy.app.auth.SecureSessionStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalTime
import java.time.ZoneId

data class StudyGoalPreferences(
    val enabled: Boolean = false,
    val timezone: String = "UTC",
    val reminderTime: String = "19:00",
    val quietStart: String = "",
    val quietEnd: String = "",
    val dailyGoalMinutes: Int = 30,
    val weeklyGoalDays: Int = 5
) {
    fun withGoals(dailyMinutes: Int, weeklyDays: Int): StudyGoalPreferences {
        require(dailyMinutes in 0..240) { "Daily study goal must be between 0 and 240 minutes." }
        require(weeklyDays in 1..7) { "Weekly study goal must be between 1 and 7 days." }
        return copy(dailyGoalMinutes = dailyMinutes, weeklyGoalDays = weeklyDays)
    }

    fun validateReminderSettings(): StudyGoalPreferences {
        val zone = runCatching { ZoneId.of(timezone) }.getOrNull()
        require(zone != null && (timezone == "UTC" || timezone.contains('/') || timezone == "GMT")) {
            "Timezone must be a valid IANA zone."
        }
        require(isValidWallClock(reminderTime)) {
            "Reminder time must use HH:mm."
        }
        val hasStart = quietStart.isNotBlank()
        val hasEnd = quietEnd.isNotBlank()
        require(hasStart == hasEnd) { "Quiet start and end must both be set or both be empty." }
        if (hasStart) {
            require(isValidWallClock(quietStart) && isValidWallClock(quietEnd)) {
                "Quiet hours must use HH:mm."
            }
            require(LocalTime.parse(quietStart) != LocalTime.parse(quietEnd)) {
                "Quiet start and end must differ."
            }
        }
        return this
    }

    private fun isValidWallClock(value: String): Boolean {
        val parsed = runCatching { LocalTime.parse(value) }.getOrNull() ?: return false
        return parsed.toString() == value
    }

    fun toJson(): JSONObject = JSONObject()
        .put("enabled", enabled)
        .put("timezone", timezone)
        .put("reminderTime", reminderTime)
        .put("quietStart", quietStart)
        .put("quietEnd", quietEnd)
        .put("dailyGoalMinutes", dailyGoalMinutes)
        .put("weeklyGoalDays", weeklyGoalDays)

    companion object {
        fun fromJson(json: JSONObject): StudyGoalPreferences = StudyGoalPreferences(
            enabled = json.optBoolean("enabled", false),
            timezone = json.optString("timezone", "UTC"),
            reminderTime = json.optString("reminderTime", "19:00"),
            quietStart = json.optString("quietStart", ""),
            quietEnd = json.optString("quietEnd", ""),
            dailyGoalMinutes = json.optInt("dailyGoalMinutes", 30),
            weeklyGoalDays = json.optInt("weeklyGoalDays", 5)
        )
    }
}

class StudyGoalPreferencesRepository(private val context: Context) {
    suspend fun load(baseUrl: String): StudyGoalPreferences = withContext(Dispatchers.IO) {
        request(baseUrl, "GET", null)
    }

    suspend fun saveGoals(
        baseUrl: String,
        current: StudyGoalPreferences,
        dailyGoalMinutes: Int,
        weeklyGoalDays: Int
    ): StudyGoalPreferences = withContext(Dispatchers.IO) {
        request(baseUrl, "PUT", current.withGoals(dailyGoalMinutes, weeklyGoalDays).toJson())
    }

    private fun request(baseUrl: String, method: String, body: JSONObject?): StudyGoalPreferences {
        val token = SecureSessionStore(context).accessToken()?.takeIf(String::isNotBlank)
            ?: throw IllegalStateException("Sign in to manage your study goals.")
        if (body != null) StudyGoalPreferences.fromJson(body).validateReminderSettings()
        val connection = (URL(baseUrl.trimEnd('/') + "/api/v1/me/reminder-preferences")
            .openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 8000
            readTimeout = 10000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
        }
        try {
            if (body != null) {
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val payload = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                throw IllegalStateException("Study goal preferences request failed (HTTP $status).")
            }
            return StudyGoalPreferences.fromJson(JSONObject(payload))
        } finally {
            connection.disconnect()
        }
    }
}
