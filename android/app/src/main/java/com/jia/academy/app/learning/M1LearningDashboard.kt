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
import androidx.compose.material3.Slider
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
import com.jia.academy.app.auth.SecureSessionStore
import com.jia.academy.app.assessment.StudyPlanBudget
import com.jia.academy.app.assessment.StudyPlanScreen
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import java.util.TimeZone
import java.util.UUID
import kotlin.math.roundToInt
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
    val goalsRepository = remember(context) { StudyGoalPreferencesRepository(context) }
    val commitmentRepository = remember(context) { LearnerCommitmentRepository(context) }
    val pendingSessionStore = remember(context) { PendingCommitmentSessionStore(context) }
    val scope = rememberCoroutineScope()
    var plan by remember { mutableStateOf<com.jia.academy.app.assessment.JiaStudyPlan?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var goalError by remember { mutableStateOf<String?>(null) }
    var goalPreferences by remember { mutableStateOf<StudyGoalPreferences?>(null) }
    var savingGoals by remember { mutableStateOf(false) }
    var commitment by remember { mutableStateOf<LearnerCommitmentSnapshot?>(null) }
    var commitmentError by remember { mutableStateOf<String?>(null) }
    var recordingSession by remember { mutableStateOf(false) }
    var sessionMinutes by rememberSaveable { mutableIntStateOf(30) }
    var pendingSessionId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingSessionOwner by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingSessionTimezone by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingSessionMinutes by rememberSaveable { mutableIntStateOf(30) }
    var pendingSessionLoaded by remember { mutableStateOf(false) }
    var availableMinutes by rememberSaveable { mutableIntStateOf(30) }
    var dailyGoalMinutes by rememberSaveable { mutableIntStateOf(30) }
    var weeklyGoalDays by rememberSaveable { mutableIntStateOf(5) }

    suspend fun refresh() {
        loading = true
        runCatching { repository.load(baseUrl, availableMinutes) }
            .onSuccess { plan = it; error = null }
            .onFailure { error = it.message ?: "Unable to load your study plan." }
        loading = false
    }
    suspend fun refreshCommitment() {
        runCatching { commitmentRepository.load(baseUrl, TimeZone.getDefault().id) }
            .onSuccess { commitment = it; commitmentError = null }
            .onFailure { commitmentError = it.message ?: "Unable to load commitment progress." }
    }
    suspend fun loadGoals() {
        runCatching { goalsRepository.load(baseUrl) }
            .onSuccess {
                goalPreferences = it
                dailyGoalMinutes = it.dailyGoalMinutes.coerceIn(0, 240)
                weeklyGoalDays = it.weeklyGoalDays.coerceIn(1, 7)
                goalError = null
            }
            .onFailure { goalError = it.message ?: "Unable to load study goals." }
    }
    LaunchedEffect(Unit) {
        val owner = SecureSessionStore(context).userId()
        pendingSessionStore.load(owner)?.let { pending ->
            pendingSessionId = pending.sessionId
            pendingSessionOwner = owner
            pendingSessionTimezone = pending.timezone
            pendingSessionMinutes = pending.minutes
        }
        pendingSessionLoaded = true
        loadGoals()
        refresh()
        refreshCommitment()
    }
    Column(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Your adaptive study plan", style = MaterialTheme.typography.headlineSmall)
        Text("Choose today's available time and your daily/weekly study goals. The server combines them with prerequisites, weak areas and due reviews.")
        Text("Available study time: $availableMinutes minutes")
        Slider(
            value = availableMinutes.toFloat(),
            onValueChange = { availableMinutes = StudyPlanBudget.snapAvailableMinutes(it) },
            valueRange = 10f..180f,
            steps = 33
        )
        Text(if (dailyGoalMinutes == 0) "Daily study goal: none" else "Daily study goal: $dailyGoalMinutes minutes")
        Slider(
            value = dailyGoalMinutes.toFloat(),
            onValueChange = { dailyGoalMinutes = StudyPlanBudget.snapDailyGoalMinutes(it) },
            valueRange = 0f..240f,
            steps = 47
        )
        Text("Weekly study target: $weeklyGoalDays days")
        Slider(
            value = weeklyGoalDays.toFloat(),
            onValueChange = { weeklyGoalDays = it.roundToInt().coerceIn(1, 7) },
            valueRange = 1f..7f,
            steps = 5
        )
        Text("Study goals do not enable reminders; your existing notification setting is preserved.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        goalError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(enabled = !savingGoals && goalPreferences != null, onClick = {
            scope.launch {
                val current = goalPreferences ?: return@launch
                savingGoals = true
                runCatching {
                    goalsRepository.saveGoals(baseUrl, current, dailyGoalMinutes, weeklyGoalDays)
                }.onSuccess {
                    goalPreferences = it
                    goalError = null
                    refresh()
                    refreshCommitment()
                }.onFailure {
                    goalError = it.message ?: "Unable to save study goals."
                }
                savingGoals = false
            }
        }) { Text(if (savingGoals) "Saving goals…" else "Save study goals") }
        commitment?.let { progress ->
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
                    "Suggested next daily goal: ${suggestion.recommendedGoalMinutes} minutes " +
                        "(recommendation only)",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        commitmentError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Text("Record study time")
        Text("Session duration: ${if (pendingSessionId != null) pendingSessionMinutes else sessionMinutes} minutes")
        Slider(
            value = (if (pendingSessionId != null) pendingSessionMinutes else sessionMinutes).toFloat(),
            onValueChange = { sessionMinutes = ((it / 5f).roundToInt() * 5).coerceIn(5, 240) },
            valueRange = 5f..240f,
            steps = 46,
            enabled = pendingSessionId == null && !recordingSession
        )
        Button(enabled = commitment != null && !recordingSession && pendingSessionLoaded, onClick = {
            scope.launch {
                val activeOwner = SecureSessionStore(context).userId()
                val existingSessionCanBeRetried = !activeOwner.isNullOrBlank() && pendingSessionId != null && pendingSessionOwner == activeOwner
                val pending = if (existingSessionCanBeRetried) {
                    PendingCommitmentSession(
                        pendingSessionId!!, pendingSessionMinutes,
                        pendingSessionTimezone ?: TimeZone.getDefault().id
                    )
                } else {
                    PendingCommitmentSession(
                        UUID.randomUUID().toString(), sessionMinutes, TimeZone.getDefault().id
                    )
                }
                recordingSession = true
                if (!existingSessionCanBeRetried && !pendingSessionStore.save(activeOwner, pending)) {
                    commitmentError = "Could not persist a retry-safe session. Please sign in again."
                    recordingSession = false
                    return@launch
                }
                pendingSessionId = pending.sessionId
                pendingSessionOwner = activeOwner
                pendingSessionTimezone = pending.timezone
                pendingSessionMinutes = pending.minutes
                runCatching {
                    commitmentRepository.recordSession(
                        baseUrl, pending.timezone, pending.minutes, pending.sessionId
                    )
                }.onSuccess {
                    commitment = it
                    commitmentError = null
                    pendingSessionStore.clear(activeOwner)
                    pendingSessionId = null
                    pendingSessionOwner = null
                    pendingSessionTimezone = null
                }.onFailure {
                    commitmentError = it.message ?: "Study time could not be recorded. Retry safely."
                }
                recordingSession = false
            }
        }) {
            Text(
                when {
                    recordingSession -> "Recording session…"
                    pendingSessionId != null -> "Retry $pendingSessionMinutes-minute session"
                    else -> "Record $sessionMinutes-minute session"
                }
            )
        }
        if (loading) Text("Building your plan…")
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        plan?.takeIf { it.isStale }?.cachedAtMillis?.let { cachedAt ->
            val refreshedAt = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date(cachedAt))
            Text(
                "Offline copy · last refreshed $refreshedAt. Your recommendations may not include recent progress or curriculum changes.",
                color = MaterialTheme.colorScheme.secondary,
                style = MaterialTheme.typography.bodySmall
            )
        }
        plan?.let { StudyPlanScreen(it) }
        Button(enabled = !loading, onClick = { scope.launch { refresh() } }) { Text("Build my plan") }
    }
}
