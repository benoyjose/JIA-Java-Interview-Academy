package com.jia.academy.app.assessment
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.util.Date
@Composable
fun StudyPlanScreen(plan: JiaStudyPlan, modifier: Modifier = Modifier) {
 Card(modifier.fillMaxWidth()) {
  Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
   Text("Your daily study plan", style = MaterialTheme.typography.titleMedium)
   if (plan.isStale) {
    val refreshed = plan.cachedAtMillis?.let { DateFormat.getDateTimeInstance().format(Date(it)) } ?: "an earlier session"
    Text("Offline copy · last refreshed $refreshed. Reconnect to build a current plan.",
     style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
   }
   Text(
   plan.dailyMinutes.toString() + " min plan · " + (if (plan.dailyGoalMinutes == 0) "no daily goal" else plan.dailyGoalMinutes.toString() + " min daily goal") + " · " +
    plan.weeklyGoalDays + " days/week · " + plan.availableMinutes + " min available",
   style = MaterialTheme.typography.bodySmall
  )
   if (plan.tasks.isEmpty()) Text("Great work—no weak topics or unfinished lessons were returned.")
   plan.tasks.forEachIndexed { index, task ->
    Column(Modifier.semantics(mergeDescendants = true) {
     contentDescription = StudyPlanTaskAccessibility.summary(task)
    }) {
     Text((index + 1).toString() + ". " + task.title + " · " + task.minutes + " min", style = MaterialTheme.typography.bodyMedium)
     Text(task.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
     if (task.unlocksLessonSlugs.isNotEmpty()) {
      Text("Unlocks: " + task.unlocksLessonSlugs.joinToString(), style = MaterialTheme.typography.labelSmall)
     }
     task.offlineAvailable?.let { available ->
      Text(
       if (available) "Available offline" else "Not downloaded · connect to open this lesson",
       style = MaterialTheme.typography.labelSmall,
       color = MaterialTheme.colorScheme.onSurfaceVariant
      )
     }
     task.dueAt?.take(10)?.let { dueDate -> Text("Due: " + dueDate, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary) }
    }
   }
  }
 }
}


@Composable
fun OfflineStudyPlanNotice(cachedAtMillis: Long, modifier: Modifier = Modifier) {
    val refreshedAt = java.text.SimpleDateFormat("dd MMM yyyy, HH:mm", java.util.Locale.getDefault())
        .format(java.util.Date(cachedAtMillis))
    Text(
        "Offline copy · last refreshed $refreshedAt. Your recommendations may not include recent progress or curriculum changes.",
        modifier = modifier,
        color = MaterialTheme.colorScheme.secondary,
        style = MaterialTheme.typography.bodySmall
    )
}
