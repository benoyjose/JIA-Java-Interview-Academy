package com.jia.academy.app.learning

import android.content.Context
import com.jia.academy.app.auth.SecureSessionStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class LearnerGoalRecommendation(
    val recommendedGoalMinutes: Int,
    val qualifyingDays: Int,
    val sampleDays: Int,
    val reason: String
)

data class LearnerCommitmentSnapshot(
    val date: String,
    val timezone: String,
    val goalMinutes: Int,
    val completedMinutes: Int,
    val goalMet: Boolean,
    val streakDays: Int,
    val weeklyGoalDays: Int,
    val completedStudyDays: Int,
    val weeklyGoalMet: Boolean,
    val goalRecommendation: LearnerGoalRecommendation?
)

object LearnerCommitmentSnapshotParser {
    fun parse(json: JSONObject): LearnerCommitmentSnapshot {
        val recommendation = json.optJSONObject("goalRecommendation")?.let {
            LearnerGoalRecommendation(
                recommendedGoalMinutes = it.getInt("recommendedGoalMinutes"),
                qualifyingDays = it.getInt("qualifyingDays"),
                sampleDays = it.getInt("sampleDays"),
                reason = it.getString("reason")
            )
        }
        return LearnerCommitmentSnapshot(
            date = json.getString("date"),
            timezone = json.getString("timezone"),
            goalMinutes = json.getInt("goalMinutes"),
            completedMinutes = json.getInt("completedMinutes"),
            goalMet = json.getBoolean("goalMet"),
            streakDays = json.getInt("streakDays"),
            weeklyGoalDays = json.getInt("weeklyGoalDays"),
            completedStudyDays = json.getInt("completedStudyDays"),
            weeklyGoalMet = json.getBoolean("weeklyGoalMet"),
            goalRecommendation = recommendation
        ).also {
            require(it.goalMinutes in 5..240)
            require(it.completedMinutes >= 0)
            require(it.streakDays >= 0)
            require(it.weeklyGoalDays in 1..7)
            require(it.completedStudyDays in 0..7)
        }
    }
}

class LearnerCommitmentRepository(
    private val context: Context,
    private val tokenProvider: () -> String? = { SecureSessionStore(context).accessToken() },
    private val connectionFactory: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection }
) {
    suspend fun load(baseUrl: String, timezone: String): LearnerCommitmentSnapshot =
        withContext(Dispatchers.IO) {
            request(baseUrl, "GET", timezone, null)
        }

    suspend fun recordSession(
        baseUrl: String,
        timezone: String,
        minutes: Int,
        sessionId: String
    ): LearnerCommitmentSnapshot = withContext(Dispatchers.IO) {
        require(minutes in 1..240)
        require(runCatching { java.util.UUID.fromString(sessionId) }.isSuccess)
        val body = JSONObject()
            .put("timezone", timezone)
            .put("minutes", minutes)
            .put("sessionId", sessionId)
        request(baseUrl, "POST", timezone, body)
    }

    private fun request(baseUrl: String, method: String, timezone: String, body: JSONObject?): LearnerCommitmentSnapshot {
        val token = tokenProvider()?.takeIf(String::isNotBlank)
            ?: throw IllegalStateException("Sign in to view or record study commitments.")
        val encodedTimezone = URLEncoder.encode(timezone, Charsets.UTF_8.name())
        val suffix = if (method == "GET") "?timezone=$encodedTimezone" else "/sessions"
        val connection = connectionFactory(URL(baseUrl.trimEnd('/') + "/api/v1/me/commitment" + suffix)).apply {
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
            if (status == 401 || status == 403) {
                throw IllegalStateException("Your session expired. Sign in again to record study time.")
            }
            if (status !in 200..299) {
                throw IOException("Study commitment request failed (HTTP $status).")
            }
            return LearnerCommitmentSnapshotParser.parse(JSONObject(payload))
        } finally {
            connection.disconnect()
        }
    }
}
