package com.jia.academy.app.learning

import com.jia.academy.app.catalogue.LessonDetail
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.random.Random
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder

/**
 * App-facing release downloader. The server filters the manifest by the current session's
 * entitlement and independently rechecks access for every lesson body.
 */
internal class OfflineLibraryDownloadController(
    private val baseUrl: String,
    private val store: OfflineLearningStore,
    private val accessToken: () -> String?,
    private val transport: ProgressSyncHttpTransport = UrlConnectionProgressSyncTransport(),
    private val retryDelay: suspend (Long) -> Unit = { delay(it) }
) {
    private suspend fun executeWithRetry(url: String, token: String?): SyncHttpResponse {
        var attempt = 1
        while (true) {
            val response = try {
                withContext(Dispatchers.IO) { transport.execute(url, "GET", token, null) }
            } catch (error: IOException) {
                if (!ProgressSyncRetryPolicy.shouldRetry(attempt, 503)) throw error
                null
            }
            if (response != null && !ProgressSyncRetryPolicy.shouldRetry(attempt, response.status)) {
                return response
            }
            if (attempt >= ProgressSyncRetryPolicy.MAX_ATTEMPTS) {
                return response ?: throw IOException("Offline content download failed after bounded retries")
            }
            val jitter = Random.nextDouble(0.0, 0.2)
            retryDelay(ProgressSyncRetryPolicy.delayMillis(attempt, jitter))
            attempt++
        }
    }

    suspend fun downloadLatest(onProgress: (OfflineDownloadProgress) -> Unit = {}): OfflineDownloadSummary {
        val apiBase = baseUrl.trimEnd('/') + "/api/v1"
        val token = accessToken()?.takeIf(String::isNotBlank)
        val manifestResponse = executeWithRetry("$apiBase/content/releases/latest", token)
        when {
            manifestResponse.status == 404 ->
                throw IllegalStateException("No published offline content release is available")
            manifestResponse.status == 401 || manifestResponse.status == 403 ->
                throw IllegalStateException("Sign in again to refresh your offline library")
            manifestResponse.status == 408 || manifestResponse.status == 429 || manifestResponse.status >= 500 ->
                throw IOException("Offline release lookup failed temporarily (HTTP ${manifestResponse.status})")
            manifestResponse.status !in 200..299 ->
                throw IllegalStateException("Offline release lookup was rejected (HTTP ${manifestResponse.status})")
        }
        val manifest = OfflineReleaseManifest.parse(JSONObject(manifestResponse.body))
        val coordinator = OfflineManifestDownloadCoordinator(store, loadLesson = { slug ->
            val encodedSlug = URLEncoder.encode(slug, Charsets.UTF_8.name())
            val response = executeWithRetry("$apiBase/content/releases/${manifest.version}/lessons/$encodedSlug", token)
            when {
                response.status == 401 || response.status == 403 ->
                    throw IllegalStateException("Your sign-in or premium access is no longer valid for this lesson")
                response.status == 408 || response.status == 429 || response.status >= 500 ->
                    throw IOException("Lesson download failed temporarily (HTTP ${response.status})")
                response.status !in 200..299 ->
                    throw IllegalStateException("Lesson download was rejected (HTTP ${response.status})")
            }
            val json = JSONObject(response.body)
            LessonDetail(
                json.getString("id"), json.getString("slug"), json.getString("title"),
                json.optString("summary").takeIf(String::isNotBlank),
                json.optString("difficulty", "Not specified"), json.optInt("contentRevision", 1),
                json.optString("sourceType", "Unknown"),
                json.optString("contentJson").takeIf(String::isNotBlank)
            )
        })
        return withContext(Dispatchers.IO) { coordinator.download(manifest, onProgress) }
    }
}
