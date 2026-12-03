package com.jia.academy.app.learning

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun LearnerCommitmentSummary(
    progress: LearnerCommitmentSnapshot,
    modifier: Modifier = Modifier
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            "Today: ${progress.completedMinutes}/${progress.goalMinutes} minutes" +
                if (progress.goalMet) " · daily goal met" else " · in progress"
        )
        Text(
            "Current streak: ${progress.streakDays} days · This week: " +
                "${progress.completedStudyDays}/${progress.weeklyGoalDays} study days" +
                if (progress.weeklyGoalMet) " · weekly goal met" else ""
        )
        progress.goalRecommendation?.let { suggestion ->
            Text(
                "Suggested next daily goal: ${suggestion.recommendedGoalMinutes} minutes (recommendation only)",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
