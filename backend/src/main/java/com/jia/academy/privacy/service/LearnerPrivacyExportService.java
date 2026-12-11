package com.jia.academy.privacy.service;

import com.jia.academy.security.CurrentUser;
import java.time.Instant;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Data portability export. Every learner-owned query is constrained by the
 * authenticated principal; credential material and global question content are excluded.
 */
@Service
public class LearnerPrivacyExportService {
    private static final List<String> EXCLUDED_SECTIONS = List.of(
            "credentials", "accessTokens", "refreshTokens", "providerSecrets",
            "otpSecrets", "internalRiskSignals", "adminOnlyNotes", "answerKeys", "hiddenTests");

    private final JdbcTemplate jdbc;

    public LearnerPrivacyExportService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> export(CurrentUser principal) {
        var result = new LinkedHashMap<String, Object>();
        var userId = principal.id();
        var generatedAt = Instant.now().toString();

        result.put("formatVersion", 1);
        result.put("generatedAt", generatedAt);
        result.put("profile", jdbc.queryForList(
                "SELECT id, name, email, status FROM users WHERE id = ?", userId));
        result.put("lessonProgress", jdbc.queryForList(
                "SELECT lesson_id, content_revision, status, progress_percent, last_position_json, started_at, completed_at, updated_at FROM learner_lesson_progress WHERE user_id = ? ORDER BY updated_at DESC",
                userId));
        result.put("progressEvents", jdbc.queryForList("""
                SELECT event_id, academy_code, event_type, schema_version, occurred_at,
                       received_at, lesson_id, payload
                FROM learner_progress_events
                WHERE user_id = ? ORDER BY occurred_at DESC, event_id DESC
                """, userId));
        result.put("bookmarks", jdbc.queryForList(
                "SELECT lesson_id, created_at FROM learner_bookmarks WHERE user_id = ? ORDER BY created_at DESC",
                userId));
        result.put("quizAttempts", jdbc.queryForList(
                "SELECT id, academy_id, technology_id, category_id, difficulty, mode, status, question_count, correct_count, score_percent, started_at, submitted_at, duration_seconds FROM quiz_attempts WHERE user_id = ? ORDER BY started_at DESC",
                userId));
        result.put("quizResponses", jdbc.queryForList("""
                SELECT qa.attempt_id, qa.position, qa.response_json, qa.is_correct,
                       qa.marks_awarded, qa.time_spent_ms, qa.answered_at
                FROM quiz_attempt_answers qa
                JOIN quiz_attempts a ON a.id = qa.attempt_id
                WHERE a.user_id = ? ORDER BY a.started_at DESC, qa.position
                """, userId));
        result.put("revisionSchedule", jdbc.queryForList(
                "SELECT academy_id, lesson_id, stage, due_at, last_completed_at, updated_at FROM learner_revision_schedules WHERE user_id = ? ORDER BY due_at",
                userId));
        result.put("notificationPreferences", jdbc.queryForList(
                "SELECT academy_id, reminders_enabled, push_enabled, quiet_start, quiet_end, timezone, updated_at FROM learner_notification_preferences WHERE user_id = ?",
                userId));
        result.put("notifications", jdbc.queryForList(
                "SELECT id, academy_id, notification_type, title, message, payload, status, scheduled_at, sent_at, created_at FROM learner_notifications WHERE user_id = ? ORDER BY created_at DESC",
                userId));
        result.put("dailyCommitments", jdbc.queryForList("""
                SELECT local_date, timezone, goal_minutes, completed_minutes, sessions_completed,
                       created_at, updated_at
                FROM learner_daily_commitments WHERE user_id = ? ORDER BY local_date DESC
                """, userId));
        result.put("commitmentSessions", jdbc.queryForList("""
                SELECT session_id, local_date, minutes, created_at
                FROM learner_commitment_sessions WHERE user_id = ? ORDER BY created_at DESC, session_id
                """, userId));

        result.put("manifest", Map.of(
                "schemaVersion", 1,
                "generatedAtUtc", generatedAt,
                "includedSections", List.of(
                        "profile", "lessonProgress", "progressEvents", "bookmarks", "quizAttempts",
                        "quizResponses", "revisionSchedule", "notificationPreferences", "notifications",
                        "dailyCommitments", "commitmentSessions"),
                "excludedSections", EXCLUDED_SECTIONS,
                "omissions", List.of(
                        "Credentials, tokens, OTP secrets and provider secrets are never exported.",
                        "Internal risk signals and administrator-only notes are excluded.",
                        "Global question banks, answer keys, hidden tests and third-party licensed lesson bodies are not exported.")));

        return result;
    }
}
