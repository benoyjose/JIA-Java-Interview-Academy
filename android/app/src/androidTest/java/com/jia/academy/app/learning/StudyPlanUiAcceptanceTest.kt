package com.jia.academy.app.learning

import com.jia.academy.app.ComposeTestExecutionLock

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.rules.RuleChain
import org.junit.Test
import com.jia.academy.app.assessment.JiaStudyPlan
import com.jia.academy.app.assessment.JiaStudyPlanTask
import com.jia.academy.app.assessment.OfflineStudyPlanNotice
import com.jia.academy.app.assessment.StudyPlanScreen

class StudyPlanUiAcceptanceTest {
    private val composeRule = createComposeRule()

    @get:Rule
    val composeTestRules = RuleChain.outerRule(ComposeTestExecutionLock.rule()).around(composeRule)

    @Test
    fun learnerCanSeeAvailableTimeDailyGoalAndWeeklyTargetControls() {
        composeRule.setContent {
            MaterialTheme {
                StudyPlanGoalControls(
                    availableMinutes = 30,
                    dailyGoalMinutes = 0,
                    weeklyGoalDays = 5,
                    onAvailableMinutesChange = {},
                    onDailyGoalMinutesChange = {},
                    onWeeklyGoalDaysChange = {},
                )
            }
        }

        composeRule.onNodeWithText("Available study time: 30 minutes").assertIsDisplayed()
        composeRule.onNodeWithText("Daily study goal: none").assertIsDisplayed()
        composeRule.onNodeWithText("Weekly study target: 5 days").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Available study time").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Daily study goal").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Weekly study target").assertIsDisplayed()
        composeRule.onNodeWithText("Study goals do not enable reminders; your existing notification setting is preserved.")
            .assertIsDisplayed()
    }

    @Test
    fun planShowsReasonCodesUnlockTargetsDueDatesAndGoalBudget() {
        val plan = JiaStudyPlan(
            dailyMinutes = 20,
            tasks = listOf(
                JiaStudyPlanTask(
                    kind = "UNLOCK_PREREQUISITE",
                    title = "Complete Java Basics",
                    lessonSlug = "java-basics",
                    topicSlug = "java",
                    minutes = 15,
                    reason = "Required before streams",
                    reasonCode = "PREREQUISITE_REQUIRED",
                    unlocksLessonSlugs = listOf("streams", "collections"),
                ),
                JiaStudyPlanTask(
                    kind = "SPACED_REVIEW",
                    title = "Review Streams",
                    lessonSlug = "streams",
                    topicSlug = "java",
                    minutes = 5,
                    reason = "Scheduled review is due",
                    dueAt = "2026-12-03T00:00:00Z",
                    reasonCode = "REVIEW_DUE",
                ),
            ),
            planVersion = 3,
            masteryModelVersion = 1,
            curriculumFingerprint = "a".repeat(32),
            availableMinutes = 60,
            dailyGoalMinutes = 0,
            weeklyGoalDays = 4,
        )

        composeRule.setContent {
            MaterialTheme {
                Column {
                    StudyPlanScreen(plan)
                    OfflineStudyPlanNotice(1_801_234_567_000L)
                }
            }
        }

        composeRule.onNodeWithText("20 min plan · no daily goal · 4 days/week · 60 min available").assertIsDisplayed()
        composeRule.onNodeWithText("1. Complete Java Basics · 15 min").assertIsDisplayed()
        composeRule.onNodeWithText("Required before streams").assertIsDisplayed()
        composeRule.onNodeWithText("Unlocks: streams, collections").assertIsDisplayed()
        composeRule.onNodeWithText("Due: 2026-12-03").assertIsDisplayed()
        composeRule.onNodeWithText("Offline copy · last refreshed", substring = true).assertIsDisplayed()
    }
}
