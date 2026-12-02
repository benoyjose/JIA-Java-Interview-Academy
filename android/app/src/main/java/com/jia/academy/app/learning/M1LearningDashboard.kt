package com.jia.academy.app.learning

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.jia.academy.app.assessment.StudyPlanRepository
import com.jia.academy.app.assessment.StudyPlanBudget
import com.jia.academy.app.assessment.StudyPlanScreen
import kotlinx.coroutines.launch

@Composable
fun M1MasteryDashboard(baseUrl: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val repository = remember(context) { MasteryInsightsRepository(context) }
    val scope = rememberCoroutineScope()
    var topics by remember { mutableStateOf<List<TopicMastery>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var savingSlug by remember { mutableStateOf<String?>(null) }
    val confidence = remember { mutableStateMapOf<String, Float>() }

    suspend fun refresh() {
        loading = true
        runCatching { repository.load(baseUrl) }
            .onSuccess { topics = it; error = null }
            .onFailure { error = it.message ?: "Unable to load mastery evidence." }
        loading = false
    }
    LaunchedEffect(Unit) { refresh() }

    Column(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Learning progress & mastery", style = MaterialTheme.typography.headlineSmall)
        Text("Quiz evidence, lesson completion and your confidence are shown separately. Self-confidence is not a quiz result.")
        if (loading) Text("Loading your progress…")
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        TextButton(onClick = { scope.launch { refresh() } }) { Text("Refresh progress") }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(topics, key = { it.slug }) { topic ->
                val selected = confidence[topic.slug] ?: topic.confidencePercent.toFloat()
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(topic.name, style = MaterialTheme.typography.titleMedium)
                        Text(topic.masteryBand.replace('_', ' ') + " · model score " + topic.masteryScore + "/100")
                        LinearProgressIndicator(progress = { topic.masteryScore / 100f }, modifier = Modifier.fillMaxWidth())
                        Text(if (topic.answered == 0) "Quiz evidence: not assessed" else
                            "Quiz accuracy: ${topic.accuracy}% (${topic.correct}/${topic.answered})")
                        Text("${topic.completedLessons} lessons completed")
                        Text(if (topic.confidenceRecorded) "Your last confidence rating: ${topic.confidencePercent}%" else
                            "No confidence rating recorded yet")
                        Text("How confident are you with this topic?")
                        Slider(value = selected, onValueChange = { confidence[topic.slug] = it },
                            valueRange = 0f..100f, steps = 9)
                        Text("${selected.toInt()}% · personal self-assessment")
                        Button(enabled = savingSlug == null, onClick = {
                            scope.launch {
                                savingSlug = topic.slug
                                runCatching { repository.recordConfidence(baseUrl, topic.slug, selected.toInt()) }
                                    .onSuccess { confidence.remove(topic.slug); refresh() }
                                    .onFailure { error = it.message ?: "Confidence could not be saved." }
                                savingSlug = null
                            }
                        }) { Text(if (savingSlug == topic.slug) "Saving…" else "Save confidence") }
                    }
                }
            }
        }
    }
}

@Composable
fun M1StudyPlanDashboard(baseUrl: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val repository = remember(context) { StudyPlanRepository(context) }
    val scope = rememberCoroutineScope()
    var plan by remember { mutableStateOf<com.jia.academy.app.assessment.JiaStudyPlan?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var availableMinutes by rememberSaveable { mutableIntStateOf(30) }
    suspend fun refresh() {
        loading = true
        runCatching { repository.load(baseUrl, availableMinutes) }
            .onSuccess { plan = it; error = null }
            .onFailure { error = it.message ?: "Unable to load your study plan." }
        loading = false
    }
    LaunchedEffect(Unit) { refresh() }
    Column(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Your adaptive study plan", style = MaterialTheme.typography.headlineSmall)
        Text("Choose how much time you have today. Prerequisites, weak areas and due reviews are ordered by the server.")
        Text("Available study time: $availableMinutes minutes")
        Slider(
            value = availableMinutes.toFloat(),
            onValueChange = { availableMinutes = StudyPlanBudget.snapAvailableMinutes(it) },
            valueRange = 10f..180f,
            steps = 33
        )
        if (loading) Text("Building your plan…")
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        plan?.let { StudyPlanScreen(it) }
        Button(enabled = !loading, onClick = { scope.launch { refresh() } }) { Text("Build my plan") }
    }
}
