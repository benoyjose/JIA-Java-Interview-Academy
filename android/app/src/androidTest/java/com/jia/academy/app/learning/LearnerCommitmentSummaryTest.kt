package com.jia.academy.app.learning

import com.jia.academy.app.ComposeTestExecutionLock

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.rules.RuleChain
import org.junit.Test

class LearnerCommitmentSummaryTest {
    private val composeRule = createComposeRule()

    @get:Rule
    val composeTestRules = RuleChain.outerRule(ComposeTestExecutionLock.rule()).around(composeRule)

    @Test
    fun showsDailyGoalWeeklyProgressStreakAndAdvisoryRecommendation() {
        val snapshot = LearnerCommitmentSnapshot(
            date = "2026-12-02",
            timezone = "Asia/Kolkata",
            goalMinutes = 30,
            completedMinutes = 25,
            goalMet = false,
            streakDays = 4,
            weeklyGoalDays = 5,
            completedStudyDays = 3,
            weeklyGoalMet = false,
            goalRecommendation = LearnerGoalRecommendation(
                recommendedGoalMinutes = 25,
                qualifyingDays = 2,
                sampleDays = 7,
                reason = "REDUCE_FRICTION"
            )
        )

        composeRule.setContent {
            MaterialTheme { LearnerCommitmentSummary(snapshot) }
        }

        composeRule.onNodeWithText("Today: 25/30 minutes · in progress").assertIsDisplayed()
        composeRule.onNodeWithText("Current streak: 4 days · This week: 3/5 study days").assertIsDisplayed()
        composeRule.onNodeWithText(
            "Suggested next daily goal: 25 minutes (recommendation only)"
        ).assertIsDisplayed()
    }
}
