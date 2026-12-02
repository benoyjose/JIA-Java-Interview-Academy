package com.jia.academy.app.learning

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LearnerCommitmentSnapshotParserTest {
    @Test
    fun parsesDailyProgressWeeklyTargetStreakAndRecommendation() {
        val json = JSONObject(
            """
            {
              "date":"2026-12-02",
              "timezone":"Asia/Kolkata",
              "goalMinutes":30,
              "completedMinutes":25,
              "goalMet":false,
              "streakDays":4,
              "weeklyGoalDays":5,
              "completedStudyDays":3,
              "weeklyGoalMet":false,
              "goalRecommendation":{
                "recommendedGoalMinutes":25,
                "qualifyingDays":2,
                "sampleDays":7,
                "reason":"REDUCE_FRICTION"
              }
            }
            """.trimIndent()
        )

        val result = LearnerCommitmentSnapshotParser.parse(json)

        assertEquals("2026-12-02", result.date)
        assertEquals("Asia/Kolkata", result.timezone)
        assertEquals(30, result.goalMinutes)
        assertEquals(25, result.completedMinutes)
        assertFalse(result.goalMet)
        assertEquals(4, result.streakDays)
        assertEquals(5, result.weeklyGoalDays)
        assertEquals(3, result.completedStudyDays)
        assertFalse(result.weeklyGoalMet)
        assertEquals(25, result.goalRecommendation?.recommendedGoalMinutes)
        assertEquals("REDUCE_FRICTION", result.goalRecommendation?.reason)
    }

    @Test
    fun parsesMetGoalsAndAllowsOptionalRecommendation() {
        val json = JSONObject(
            """
            {
              "date":"2026-12-02",
              "timezone":"UTC",
              "goalMinutes":20,
              "completedMinutes":20,
              "goalMet":true,
              "streakDays":1,
              "weeklyGoalDays":2,
              "completedStudyDays":2,
              "weeklyGoalMet":true
            }
            """.trimIndent()
        )

        val result = LearnerCommitmentSnapshotParser.parse(json)

        assertTrue(result.goalMet)
        assertTrue(result.weeklyGoalMet)
        assertEquals(null, result.goalRecommendation)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInvalidWeeklyGoalBounds() {
        LearnerCommitmentSnapshotParser.parse(JSONObject(
            """
            {"date":"2026-12-02","timezone":"UTC","goalMinutes":30,"completedMinutes":0,
             "goalMet":false,"streakDays":0,"weeklyGoalDays":8,"completedStudyDays":0,"weeklyGoalMet":false}
            """.trimIndent()
        ))
    }
}
