package com.jia.academy.app.assessment

import android.content.Context
import kotlinx.coroutines.runBlocking
import com.jia.academy.app.catalogue.LessonDetail
import com.jia.academy.app.learning.OfflineLearningStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

@RunWith(RobolectricTestRunner::class)
class StudyPlanRepositoryTest {
    private lateinit var context: Context
    private val payload = """{
        "dailyMinutes":20,"availableMinutes":60,"dailyGoalMinutes":20,"weeklyGoalDays":4,
        "planVersion":3,"masteryModelVersion":1,"curriculumFingerprint":"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
        "tasks":[]
    }"""

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("jia_study_plan_cache", Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    @Test
    fun transientServerFailureReturnsAccountScopedStalePlanButAuthFailureDoesNot() {
        runBlocking {
        var status = 200
        val connectionFactory: (URL) -> HttpURLConnection = { url -> FakeConnection(url, { status }, payload) }
        val repository = StudyPlanRepository(context, { "test-token" to "learner-a" }, connectionFactory)

        val fresh = repository.load("https://academy.example", 60)
        assertFalse(fresh.isStale)
        assertEquals(20, fresh.dailyMinutes)

        status = 503
        val stale = repository.load("https://academy.example", 60)
        assertTrue(stale.isStale)
        assertNotNull(stale.cachedAtMillis)
        assertEquals(20, stale.dailyMinutes)
        assertEquals(60, stale.availableMinutes)
        assertThrows(IOException::class.java) {
            runBlocking { repository.load("https://academy.example", 30) }
        }
        assertThrows(IOException::class.java) {
            runBlocking { repository.load("https://academy.example", 30) }
        }

        status = 401
        assertThrows(IllegalStateException::class.java) {
            runBlocking { repository.load("https://academy.example", 60) }
        }
        }
    }

    @Test
    fun eachLessonRecommendationReportsVerifiedLocalAvailability() {
        runBlocking {
            val store = OfflineLearningStore(context)
            try {
                store.cacheLesson(LessonDetail(
                    id = "lesson-1",
                    slug = "java-basics",
                    title = "Java basics",
                    summary = null,
                    difficulty = "BEGINNER",
                    contentRevision = 1,
                    sourceType = "ADMIN_AUTHORED",
                    contentJson = """{"blocks":[]}"""
                ))
            } finally {
                store.close()
            }
            val taskPayload = payload.replace(
                "\"tasks\":[]",
                "\"tasks\":[{\"kind\":\"START_LESSON\",\"title\":\"Java basics\",\"lessonSlug\":\"java-basics\",\"minutes\":10,\"reason\":\"Start here\"},{\"kind\":\"START_LESSON\",\"title\":\"Streams\",\"lessonSlug\":\"java-streams\",\"minutes\":10,\"reason\":\"Next\"}]"
            )
            val repository = StudyPlanRepository(
                context,
                { "test-token" to "learner-a" },
                { url -> FakeConnection(url, { 200 }, taskPayload) }
            )
            val plan = repository.load("https://academy.example", 60)
            assertEquals(true, plan.tasks[0].offlineAvailable)
            assertEquals(false, plan.tasks[1].offlineAvailable)
        }
    }

    @Test
    fun cachedPlanFromAnotherAccountIsNeverUsed() {
        val repository = StudyPlanRepository(
            context,
            { "test-token" to "learner-b" },
            { url -> FakeConnection(url, { 503 }, """{"error":"unavailable"}""") }
        )
        assertThrows(IOException::class.java) {
            runBlocking { repository.load("https://academy.example", 60) }
        }
    }

    private class FakeConnection(
        url: URL,
        private val statusProvider: () -> Int,
        private val body: String
    ) : HttpURLConnection(url) {
        override fun disconnect() = Unit
        override fun usingProxy(): Boolean = false
        override fun connect() = Unit
        override fun getResponseCode(): Int = statusProvider()
        override fun getInputStream(): InputStream = ByteArrayInputStream(body.toByteArray())
        override fun getErrorStream(): InputStream = ByteArrayInputStream(body.toByteArray())
    }
}
