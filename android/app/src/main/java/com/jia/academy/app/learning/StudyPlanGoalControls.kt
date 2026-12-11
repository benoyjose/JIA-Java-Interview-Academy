package com.jia.academy.app.learning

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import com.jia.academy.app.assessment.StudyPlanBudget

@Composable
fun StudyPlanGoalControls(
    availableMinutes: Int,
    dailyGoalMinutes: Int,
    weeklyGoalDays: Int,
    onAvailableMinutesChange: (Int) -> Unit,
    onDailyGoalMinutesChange: (Int) -> Unit,
    onWeeklyGoalDaysChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Available study time: $availableMinutes minutes")
        Slider(
            modifier = Modifier.semantics { contentDescription = "Available study time" },
            value = availableMinutes.toFloat(),
            onValueChange = { onAvailableMinutesChange(StudyPlanBudget.snapAvailableMinutes(it)) },
            valueRange = 10f..180f,
            steps = 33
        )
        Text(if (dailyGoalMinutes == 0) "Daily study goal: none" else "Daily study goal: $dailyGoalMinutes minutes")
        Slider(
            modifier = Modifier.semantics { contentDescription = "Daily study goal" },
            value = dailyGoalMinutes.toFloat(),
            onValueChange = { onDailyGoalMinutesChange(StudyPlanBudget.snapDailyGoalMinutes(it)) },
            valueRange = 0f..240f,
            steps = 47
        )
        Text("Weekly study target: $weeklyGoalDays days")
        Slider(
            modifier = Modifier.semantics { contentDescription = "Weekly study target" },
            value = weeklyGoalDays.toFloat(),
            onValueChange = { onWeeklyGoalDaysChange(it.roundToInt().coerceIn(1, 7)) },
            valueRange = 1f..7f,
            steps = 5
        )
    }
}


/** Learner-owned, opt-in reminder preferences persisted with the study-goal settings. */
@Composable
fun StudyReminderSettingsControls(
    preferences: StudyGoalPreferences,
    onChange: (StudyGoalPreferences) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Study reminders", style = MaterialTheme.typography.titleMedium)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Daily study reminder")
                Text(
                    if (preferences.enabled) "Reminders are enabled" else "Reminders are paused",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                modifier = Modifier.semantics { contentDescription = "Enable daily study reminders" },
                checked = preferences.enabled,
                onCheckedChange = { onChange(preferences.copy(enabled = it)) }
            )
        }
        OutlinedTextField(
            value = preferences.reminderTime,
            onValueChange = { onChange(preferences.copy(reminderTime = it)) },
            label = { Text("Reminder time (HH:mm)") },
            supportingText = { Text("Uses your selected timezone.") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = preferences.timezone,
            onValueChange = { onChange(preferences.copy(timezone = it)) },
            label = { Text("IANA timezone") },
            supportingText = { Text("Example: Asia/Kolkata") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = preferences.quietStart,
                onValueChange = { onChange(preferences.copy(quietStart = it)) },
                label = { Text("Quiet start") },
                placeholder = { Text("22:00") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = preferences.quietEnd,
                onValueChange = { onChange(preferences.copy(quietEnd = it)) },
                label = { Text("Quiet end") },
                placeholder = { Text("07:00") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }
        Text(
            "Reminders are opt-in. Leave both quiet-hour fields empty to disable quiet hours. Saving study goals also saves these reminder settings.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
