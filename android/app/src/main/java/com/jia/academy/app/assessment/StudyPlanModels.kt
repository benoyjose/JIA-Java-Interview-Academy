package com.jia.academy.app.assessment
import kotlin.math.roundToInt
data class JiaStudyPlanTask(val kind: String, val title: String, val lessonSlug: String?, val topicSlug: String?, val minutes: Int, val reason: String, val dueAt: String? = null)
data class JiaStudyPlan(
 val dailyMinutes: Int,
 val tasks: List<JiaStudyPlanTask>,
 val planVersion: Int = 0,
 val masteryModelVersion: Int = 0,
 val curriculumFingerprint: String? = null
)
object StudyPlanBudget {
 fun clamp(minutes: Int): Int = minutes.coerceIn(10, 180)
 fun snapAvailableMinutes(minutes: Float): Int =
  ((minutes.coerceIn(10f, 180f) / 5f).roundToInt() * 5).coerceIn(10, 180)
 fun allocate(tasks: List<JiaStudyPlanTask>, requestedMinutes: Int): List<JiaStudyPlanTask> {
  var budget = clamp(requestedMinutes)
  return tasks.mapNotNull { task ->
   if (budget <= 0) return@mapNotNull null
   val amount = minOf(task.minutes.coerceAtLeast(1), budget); budget -= amount
   task.copy(minutes = amount)
  }
 }
}
