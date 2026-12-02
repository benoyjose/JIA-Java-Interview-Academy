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

        cache.save("learner-a", payload, 1_801_234_567_000L)

        assertEquals(CachedStudyPlanPayload(payload, 1_801_234_567_000L), cache.load("learner-a"))
        assertNull(cache.load("learner-b"))
        assertNull(cache.load(null))
    }

    @Test
    fun blankAccountCannotReadOrWriteASharedFallbackPlan() {
        val cache = StudyPlanCacheStore(context)
        cache.save(null, """{"dailyMinutes":30,"tasks":[]}""", 1_801_234_567_000L)
        cache.save("  ", """{"dailyMinutes":30,"tasks":[]}""", 1_801_234_567_000L)

        assertNull(cache.load(null))
        assertNull(cache.load("  "))
    }
}
