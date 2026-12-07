package com.jia.academy.app.assessment
import org.junit.Assert.assertEquals
import org.junit.Test
class StudyPlanBudgetTest {
 @Test fun clampsAndNeverOverallocates() {
  assertEquals(5, StudyPlanBudget.clamp(0)); assertEquals(180, StudyPlanBudget.clamp(500))
  assertEquals(10, StudyPlanBudget.clampAvailableMinutes(0))
  val tasks = listOf(JiaStudyPlanTask("TOPIC","Concurrency",null,"concurrency",15,"weak"), JiaStudyPlanTask("LESSON","Streams","streams",null,20,"resume"))
  val plan = StudyPlanBudget.allocate(tasks,20)
  assertEquals(20, plan.sumOf { it.minutes }); assertEquals(5, plan.last().minutes)
 }
 @Test fun prerequisiteReasonAndUnlockTargetsSurviveBudgetAllocation() {
  val task = JiaStudyPlanTask("UNLOCK_PREREQUISITE","Complete Java basics","java-basics","java",
   15,"Required before streams",null,"PREREQUISITE_REQUIRED",listOf("streams","collections"))
  val allocated = StudyPlanBudget.allocate(listOf(task),10).single()
  assertEquals("PREREQUISITE_REQUIRED", allocated.reasonCode)
  assertEquals(listOf("streams","collections"), allocated.unlocksLessonSlugs)
  assertEquals(10, allocated.minutes)
 }
 @Test fun availableTimeAndDailyGoalSlidersSnapToFiveMinuteSteps() {
  assertEquals(10, StudyPlanBudget.snapAvailableMinutes(0f))
  assertEquals(35, StudyPlanBudget.snapAvailableMinutes(36f))
  assertEquals(180, StudyPlanBudget.snapAvailableMinutes(200f))
  assertEquals(0, StudyPlanBudget.snapDailyGoalMinutes(0f))
  assertEquals(5, StudyPlanBudget.snapDailyGoalMinutes(3f))
  assertEquals(65, StudyPlanBudget.snapDailyGoalMinutes(66f))
  assertEquals(240, StudyPlanBudget.snapDailyGoalMinutes(300f))
 }
 @Test fun planModelRetainsAvailableTimeAndSavedGoalTargets() {
  val plan = JiaStudyPlan(20, emptyList(), 4, 1, "b".repeat(32), 60, 20, 4)
  assertEquals(20, plan.dailyMinutes)
  assertEquals(60, plan.availableMinutes)
  assertEquals(20, plan.dailyGoalMinutes)
  assertEquals(4, plan.weeklyGoalDays)
 }
 @Test fun emptyPlanRemainsEmpty() { assertEquals(emptyList<JiaStudyPlanTask>(), StudyPlanBudget.allocate(emptyList(),30)) }
 @Test fun versionMetadataIsRetainedOnTheStudyPlanModel() {
  val plan = JiaStudyPlan(30, listOf(JiaStudyPlanTask("SPACED_REVIEW","Review","review",null,10,"due","2026-11-30T12:00:00Z")), 3, 1, "a".repeat(32))
  assertEquals(3, plan.planVersion)
  assertEquals(1, plan.masteryModelVersion)
  assertEquals("a".repeat(32), plan.curriculumFingerprint)
  assertEquals("2026-11-30T12:00:00Z", plan.tasks.single().dueAt)
 }

 @Test fun taskAccessibilitySummaryIncludesReasonDueDateUnlocksAndOfflineState() {
  val task = JiaStudyPlanTask("SPACED_REVIEW", "Review Java", "java-review", "java", 10,
   "Retention check", "2026-12-08T09:00:00Z", "REVIEW_DUE", listOf("streams"), false)
  assertEquals("Review Java. 10 minutes. Retention check. Due 2026-12-08T09:00:00Z. Unlocks streams. Not downloaded",
   StudyPlanTaskAccessibility.summary(task))
 }
}
