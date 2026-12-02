package com.jia.academy.app.learning

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
class LearnerCommitmentRepositoryTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun recordSessionSendsStableIdAndTimezoneToAuthenticatedEndpoint() = runBlocking {
        val sessionId = UUID.randomUUID().toString()
        val connection = FakeConnection(
            URL("https://academy.example/api/v1/me/commitment/sessions"),
            snapshotJson()
        )
        var requestedUrl: URL? = null
        val repository = LearnerCommitmentRepository(
            context,
            tokenProvider = { "test-access-token" },
            connectionFactory = { url -> requestedUrl = url; connection }
        )

        val result = repository.recordSession("https://academy.example", "Asia/Kolkata", 35, sessionId)

        val request = JSONObject(connection.requestBody.toString(StandardCharsets.UTF_8.name()))
        assertEquals("POST", connection.requestMethod)
        assertEquals("/api/v1/me/commitment/sessions", requestedUrl?.path)
        assertEquals("Asia/Kolkata", request.getString("timezone"))
        assertEquals(35, request.getInt("minutes"))
        assertEquals(sessionId, request.getString("sessionId"))
        assertEquals(3, result.completedStudyDays)
        assertEquals(true, result.weeklyGoalMet)
    }

    @Test
    fun loadEncodesTimezoneAndRejectsMissingAuthentication() = runBlocking {
        val connection = FakeConnection(
            URL("https://academy.example/api/v1/me/commitment?timezone=Asia%2FKolkata"),
            snapshotJson()
        )
        var requestedUrl: URL? = null
        val repository = LearnerCommitmentRepository(
            context,
            tokenProvider = { "test-access-token" },
            connectionFactory = { url -> requestedUrl = url; connection }
        )
        repository.load("https://academy.example", "Asia/Kolkata")
        assertEquals("/api/v1/me/commitment", requestedUrl?.path)
        assertEquals("timezone=Asia%2FKolkata", requestedUrl?.query)

        val unauthenticated = LearnerCommitmentRepository(context, tokenProvider = { null })
        assertThrows(IllegalStateException::class.java) {
            runBlocking { unauthenticated.load("https://academy.example", "UTC") }
        }
        Unit
    }

    private fun snapshotJson(): String = """
        {
          "date":"2026-12-02","timezone":"Asia/Kolkata","goalMinutes":35,
          "completedMinutes":35,"goalMet":true,"streakDays":3,
          "weeklyGoalDays":4,"completedStudyDays":3,"weeklyGoalMet":true,
          "goalRecommendation":{"recommendedGoalMinutes":40,"qualifyingDays":5,
            "sampleDays":7,"reason":"CONSISTENT_PROGRESS"}
        }
    """.trimIndent()

    private class FakeConnection(url: URL, private val response: String) : HttpURLConnection(url) {
        val requestBody = ByteArrayOutputStream()
        override fun connect() = Unit
        override fun disconnect() = Unit
        override fun usingProxy(): Boolean = false
        override fun getResponseCode(): Int = 200
        override fun getInputStream() = ByteArrayInputStream(response.toByteArray(StandardCharsets.UTF_8))
        override fun getOutputStream() = requestBody
    }
}
