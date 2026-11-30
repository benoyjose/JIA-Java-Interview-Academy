package com.jia.academy.app.assessment
import org.junit.Assert.assertEquals
import org.junit.Test
class StudyPlanBudgetTest {
 @Test fun clampsAndNeverOverallocates() {
  assertEquals(10, StudyPlanBudget.clamp(0)); assertEquals(180, StudyPlanBudget.clamp(500))
  val tasks = listOf(JiaStudyPlanTask("TOPIC","Concurrency",null,"concurrency",15,"weak"), JiaStudyPlanTask("LESSON","Streams","streams",null,20,"resume"))
  val plan = StudyPlanBudget.allocate(tasks,20)
  assertEquals(20, plan.sumOf { it.minutes }); assertEquals(5, plan.last().minutes)
 }
 @Test fun emptyPlanRemainsEmpty() { assertEquals(emptyList<JiaStudyPlanTask>(), StudyPlanBudget.allocate(emptyList(),30)) }

 @Test fun versionMetadataIsRetainedOnTheStudyPlanModel() {
  val plan = JiaStudyPlan(30, emptyList(), 3, 1, "a".repeat(32))
  assertEquals(3, plan.planVersion)
  assertEquals(1, plan.masteryModelVersion)
  assertEquals("a".repeat(32), plan.curriculumFingerprint)
 }

}
