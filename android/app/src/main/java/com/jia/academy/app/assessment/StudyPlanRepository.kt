package com.jia.academy.app.assessment

import android.content.Context
import com.jia.academy.app.auth.SecureSessionStore
import com.jia.academy.app.api.AcademyAppIdentity
import com.jia.academy.app.learning.OfflineLearningStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class StudyPlanRepository(
    private val context: Context,
    private val sessionProvider: () -> Pair<String?, String?> = {
        val session = SecureSessionStore(context)
        session.accessToken() to session.userId()
    },
    private val connectionFactory: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection }
) {
    suspend fun load(baseUrl: String, dailyMinutes: Int = 30): JiaStudyPlan = withContext(Dispatchers.IO) {
        val (sessionToken, userId) = sessionProvider()
        val token = sessionToken?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Sign in to generate your personalized study plan.")
        val cache = StudyPlanCacheStore(context)
        val url = baseUrl.trimEnd('/') + "/api/v1/me/study-plan?dailyMinutes=" +
            StudyPlanBudget.clampAvailableMinutes(dailyMinutes)
        val connection = connectionFactory(URL(url)).apply {
            AcademyAppIdentity.headers().forEach { (name, value) -> setRequestProperty(name, value) }
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 10000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Authorization", "Bearer $token")
        }
        try {
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val payload = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                if (status >= 500 || status == 408 || status == 429) {
                    throw IOException("Study plan service is temporarily unavailable (HTTP $status).")
                }
                throw IllegalStateException("Study plan request failed (HTTP $status).")
            }
            val plan = parsePlan(payload, dailyMinutes, isStale = false, cachedAtMillis = null)
            cache.save(userId, dailyMinutes, payload)
            plan
        } catch (failure: IOException) {
            val cached = cache.load(userId, dailyMinutes) ?: throw failure
            runCatching {
                parsePlan(cached.json, dailyMinutes, isStale = true, cachedAtMillis = cached.savedAtMillis)
            }.getOrElse {
                cache.remove(userId, dailyMinutes)
                throw failure
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun parsePlan(
        payload: String,
        requestedMinutes: Int,
        isStale: Boolean,
        cachedAtMillis: Long?
    ): JiaStudyPlan {
        val json = JSONObject(payload)
        val tasks = json.optJSONArray("tasks")
        val offlineStore = OfflineLearningStore(context)
        val parsed = try {
            (0 until (tasks?.length() ?: 0)).map { index ->
                val item = tasks!!.getJSONObject(index)
                val lessonSlug = item.optString("lessonSlug").takeIf { it.isNotBlank() && it != "null" }
                JiaStudyPlanTask(
                    item.optString("kind"),
                    item.optString("title"),
                    lessonSlug,
                    item.optString("topicSlug").takeIf { it.isNotBlank() && it != "null" },
                    item.optInt("minutes", 10),
                    item.optString("reason"),
                    item.optString("dueAt").takeIf { it.isNotBlank() && it != "null" },
                    item.optString("reasonCode", "RECOMMENDED"),
                    (0 until (item.optJSONArray("unlocksLessonSlugs")?.length() ?: 0)).map { unlockIndex ->
                        item.getJSONArray("unlocksLessonSlugs").getString(unlockIndex)
                    },
                    lessonSlug?.let { slug -> runCatching { offlineStore.cachedLesson(slug) != null }.getOrDefault(false) }
                )
            }
        } finally {
            offlineStore.close()
        }
        val effectiveBudget = StudyPlanBudget.clamp(json.optInt("dailyMinutes", requestedMinutes))
        return JiaStudyPlan(
            effectiveBudget,
            StudyPlanBudget.allocate(parsed, effectiveBudget),
            json.optInt("planVersion", 0),
            json.optInt("masteryModelVersion", 0),
            json.optString("curriculumFingerprint").takeIf { it.matches(Regex("[a-f0-9]{32}")) },
            json.optInt("availableMinutes", requestedMinutes),
            json.optInt("dailyGoalMinutes", 30),
            json.optInt("weeklyGoalDays", 5),
            isStale,
            cachedAtMillis
        )
    }
}
