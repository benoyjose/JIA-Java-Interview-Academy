package com.jia.academy.app.assessment

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class StudyPlanCacheStoreTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("jia_study_plan_cache", Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    @Test
    fun cachedPlanAndTimestampAreIsolatedByAuthenticatedAccount() {
        val cache = StudyPlanCacheStore(context)
        val payload = """{"dailyMinutes":20,"tasks":[]}"""

        cache.save("learner-a", 30, payload, 1_801_234_567_000L)

        assertEquals(CachedStudyPlanPayload(payload, 1_801_234_567_000L), cache.load("learner-a", 30))
        assertNull(cache.load("learner-b", 30))
        assertNull(cache.load(null, 30))
    }

    @Test
    fun differentAvailableTimeBudgetsDoNotReuseAnOlderPlan() {
        val cache = StudyPlanCacheStore(context)
        val thirtyMinutePlan = """{"dailyMinutes":20,"availableMinutes":30,"tasks":[]}"""
        val ninetyMinutePlan = """{"dailyMinutes":45,"availableMinutes":90,"tasks":[]}"""
        cache.save("learner-a", 30, thirtyMinutePlan, 1_801_234_567_000L)
        cache.save("learner-a", 90, ninetyMinutePlan, 1_801_234_568_000L)

        assertEquals(thirtyMinutePlan, cache.load("learner-a", 30)?.json)
        assertEquals(ninetyMinutePlan, cache.load("learner-a", 90)?.json)
        assertNull(cache.load("learner-a", 60))
    }

    @Test
    fun blankAccountCannotReadOrWriteASharedFallbackPlan() {
        val cache = StudyPlanCacheStore(context)
        cache.save(null, 30, """{"dailyMinutes":30,"tasks":[]}""", 1_801_234_567_000L)
        cache.save("  ", 30, """{"dailyMinutes":30,"tasks":[]}""", 1_801_234_567_000L)

        assertNull(cache.load(null, 30))
        assertNull(cache.load("  ", 30))
    }
}
