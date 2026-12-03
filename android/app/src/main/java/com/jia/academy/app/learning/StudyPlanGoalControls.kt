package com.jia.academy.app.learning

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
        Text(
            "Study goals do not enable reminders; your existing notification setting is preserved.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
