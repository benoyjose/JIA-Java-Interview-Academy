package com.jia.academy.app.assessment

import kotlin.math.roundToInt
data class JiaStudyPlanTask(
 val kind: String, val title: String, val lessonSlug: String?, val topicSlug: String?,
 val minutes: Int, val reason: String, val dueAt: String? = null,
 val reasonCode: String = "RECOMMENDED", val unlocksLessonSlugs: List<String> = emptyList(),
 val offlineAvailable: Boolean? = null
)
data class JiaStudyPlan(
 val dailyMinutes: Int,
 val tasks: List<JiaStudyPlanTask>,
 val planVersion: Int = 0,
 val masteryModelVersion: Int = 0,
 val curriculumFingerprint: String? = null,
 val availableMinutes: Int = dailyMinutes,
 val dailyGoalMinutes: Int = 30,
 val weeklyGoalDays: Int = 5,
 val isStale: Boolean = false,
 val cachedAtMillis: Long? = null
)
object StudyPlanBudget {
 fun clamp(minutes: Int): Int = minutes.coerceIn(5, 180)
 fun clampAvailableMinutes(minutes: Int): Int = minutes.coerceIn(10, 180)
 fun snapAvailableMinutes(minutes: Float): Int = ((minutes.coerceIn(10f, 180f) / 5f).roundToInt() * 5).coerceIn(10, 180)
 fun snapDailyGoalMinutes(minutes: Float): Int { val value = minutes.coerceIn(0f, 240f); return if (value < 2.5f) 0 else ((value / 5f).roundToInt() * 5).coerceIn(5, 240) }
 fun allocate(tasks: List<JiaStudyPlanTask>, requestedMinutes: Int): List<JiaStudyPlanTask> {
  var budget = clamp(requestedMinutes)
  return tasks.mapNotNull { task ->
   if (budget <= 0) return@mapNotNull null
   val amount = minOf(task.minutes.coerceAtLeast(1), budget); budget -= amount
   task.copy(minutes = amount)
  }
 }
}


/** A single spoken summary keeps all recommendation details together for TalkBack users. */
internal object StudyPlanTaskAccessibility {
 fun summary(task: JiaStudyPlanTask): String = buildList {
  add(task.title)
  add("${task.minutes} minutes")
  add(task.reason)
  task.dueAt?.takeIf(String::isNotBlank)?.let { add("Due $it") }
  if (task.unlocksLessonSlugs.isNotEmpty()) add("Unlocks ${task.unlocksLessonSlugs.joinToString()}")
  task.offlineAvailable?.let { add(if (it) "Available offline" else "Not downloaded") }
 }.joinToString(". ")
}
