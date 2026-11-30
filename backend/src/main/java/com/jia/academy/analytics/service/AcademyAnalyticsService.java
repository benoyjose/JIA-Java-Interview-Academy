package com.jia.academy.analytics.service;

import com.jia.academy.learning.service.MasteryRuleEngine;
import com.jia.academy.security.CurrentUser;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Read-only, database-aggregated academy analytics. Every activity query is
 * academy-scoped and learner PII is deliberately excluded from the response.
 */
@Service
public class AcademyAnalyticsService {
    private final JdbcTemplate jdbc;
    private final MasteryRuleEngine mastery = new MasteryRuleEngine();

    public AcademyAnalyticsService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public AnalyticsSummary summary(CurrentUser actor, int windowDays) {
        if (windowDays < 1 || windowDays > 365) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "windowDays must be between 1 and 365");
        }
        UUID academyId = primaryAcademyId(actor);
        Instant cutoff = Instant.now().minusSeconds(windowDays * 86_400L);

        SummaryRow row = jdbc.query("""
                SELECT a.id AS academy_id, a.code AS academy_code,
                    (SELECT COUNT(DISTINCT u.id)
                     FROM academy_memberships am
                     JOIN users u ON u.id=am.user_id
                     JOIN user_roles ur ON ur.user_id=u.id
                     JOIN roles r ON r.id=ur.role_id AND r.code='LEARNER'
                     WHERE am.academy_id=a.id AND am.status='ACTIVE' AND u.status='ACTIVE') AS total_learners,
                    (SELECT COUNT(DISTINCT activity.user_id) FROM (
                        SELECT lp.user_id
                        FROM learner_lesson_progress lp
                        JOIN lessons l ON l.id=lp.lesson_id
                        JOIN categories c ON c.id=l.category_id
                        JOIN technologies t ON t.id=c.technology_id
                        WHERE t.academy_id=a.id AND lp.updated_at>=?
                        UNION
                        SELECT qa.user_id FROM quiz_attempts qa
                        WHERE qa.academy_id=a.id AND qa.started_at>=?
                        UNION
                        SELECT rs.user_id FROM learner_revision_schedules rs
                        WHERE rs.academy_id=a.id AND rs.updated_at>=?
                        UNION
                        SELECT e.user_id FROM learner_progress_events e
                        WHERE e.academy_code=a.id::text AND e.occurred_at>=?
                    ) activity
                    JOIN academy_memberships am ON am.user_id=activity.user_id AND am.academy_id=a.id AND am.status='ACTIVE'
                    JOIN users u ON u.id=activity.user_id AND u.status='ACTIVE'
                    JOIN user_roles ur ON ur.user_id=u.id
                    JOIN roles r ON r.id=ur.role_id AND r.code='LEARNER') AS active_learners,
                    (SELECT COUNT(*)
                     FROM learner_lesson_progress lp
                     JOIN lessons l ON l.id=lp.lesson_id
                     JOIN categories c ON c.id=l.category_id
                     JOIN technologies t ON t.id=c.technology_id
                     JOIN academy_memberships am ON am.user_id=lp.user_id AND am.academy_id=a.id AND am.status='ACTIVE'
                     JOIN users u ON u.id=lp.user_id AND u.status='ACTIVE'
                     WHERE t.academy_id=a.id AND lp.status='COMPLETED'
                       AND EXISTS (SELECT 1 FROM user_roles ur JOIN roles r ON r.id=ur.role_id
                                   WHERE ur.user_id=u.id AND r.code='LEARNER')) AS lessons_completed,
                    (SELECT COUNT(*) FROM learner_progress_events e
                     JOIN academy_memberships am ON am.user_id=e.user_id AND am.academy_id=a.id AND am.status='ACTIVE'
                     JOIN lessons l ON l.id=e.lesson_id
                     JOIN categories c ON c.id=l.category_id
                     JOIN technologies t ON t.id=c.technology_id
                     WHERE e.academy_code=a.id::text AND e.event_type='LESSON_STARTED'
                       AND e.occurred_at>=? AND t.academy_id=a.id) AS lesson_views,
                    (SELECT COUNT(*) FROM learner_progress_events e
                     JOIN academy_memberships am ON am.user_id=e.user_id AND am.academy_id=a.id AND am.status='ACTIVE'
                     JOIN lessons l ON l.id=e.lesson_id
                     JOIN categories c ON c.id=l.category_id
                     JOIN technologies t ON t.id=c.technology_id
                     WHERE e.academy_code=a.id::text AND e.event_type='LESSON_COMPLETED'
                       AND e.occurred_at>=? AND t.academy_id=a.id) AS lesson_completion_events,
                    (SELECT COUNT(*) FROM learner_progress_events e
                     JOIN academy_memberships am ON am.user_id=e.user_id AND am.academy_id=a.id AND am.status='ACTIVE'
                     WHERE e.academy_code=a.id::text AND e.event_type='REVIEW_COMPLETED'
                       AND e.occurred_at>=?) AS review_completions,
                    (SELECT COUNT(*) FROM quiz_attempts qa
                     WHERE qa.academy_id=a.id AND qa.status='SUBMITTED' AND qa.submitted_at>=?) AS quiz_attempts,
                    (SELECT AVG(qa.score_percent) FROM quiz_attempts qa
                     WHERE qa.academy_id=a.id AND qa.status='SUBMITTED' AND qa.submitted_at>=?
                       AND qa.score_percent IS NOT NULL) AS average_score,
                    (SELECT COUNT(*) FROM quiz_attempts qa
                     WHERE qa.academy_id=a.id AND qa.status='SUBMITTED' AND qa.submitted_at>=?
                       AND qa.score_percent IS NOT NULL) AS scored_attempts,
                    (SELECT COUNT(*) FROM quiz_attempt_answers aa
                     JOIN quiz_attempts qa ON qa.id=aa.attempt_id
                     WHERE qa.academy_id=a.id AND qa.status='SUBMITTED' AND qa.submitted_at>=?
                       AND aa.is_correct IS NOT NULL) AS questions_answered,
                    (SELECT COUNT(*) FROM quiz_attempt_answers aa
                     JOIN quiz_attempts qa ON qa.id=aa.attempt_id
                     WHERE qa.academy_id=a.id AND qa.status='SUBMITTED' AND qa.submitted_at>=?
                       AND aa.is_correct=TRUE) AS correct_answers
                FROM academies a WHERE a.id=? AND a.status='ACTIVE'
                """, (rs, n) -> new SummaryRow(
                    rs.getObject("academy_id", UUID.class), rs.getString("academy_code"),
                    rs.getLong("total_learners"), rs.getLong("active_learners"),
                    rs.getLong("lessons_completed"), rs.getLong("lesson_views"),
                    rs.getLong("lesson_completion_events"), rs.getLong("review_completions"),
                    rs.getLong("quiz_attempts"), rs.getBigDecimal("average_score"),
                    rs.getLong("scored_attempts"), rs.getLong("questions_answered"),
                    rs.getLong("correct_answers")),
                Timestamp.from(cutoff), Timestamp.from(cutoff), Timestamp.from(cutoff), Timestamp.from(cutoff),
                Timestamp.from(cutoff), Timestamp.from(cutoff), Timestamp.from(cutoff),
                Timestamp.from(cutoff), Timestamp.from(cutoff), Timestamp.from(cutoff),
                Timestamp.from(cutoff), Timestamp.from(cutoff), academyId)
                .stream().findFirst().orElseThrow(() ->
                        new ResponseStatusException(HttpStatus.FORBIDDEN, "Active academy membership is required"));

        List<TopicActivity> topics = jdbc.query("""
                SELECT t.slug AS topic_slug,t.name AS topic_name,COUNT(*) AS attempts,
                       AVG(qa.score_percent) AS average_score
                FROM quiz_attempts qa
                JOIN technologies t ON t.id=qa.technology_id AND t.academy_id=qa.academy_id
                WHERE qa.academy_id=? AND qa.status='SUBMITTED' AND qa.submitted_at>=?
                GROUP BY t.slug,t.name
                ORDER BY attempts DESC,t.name ASC
                LIMIT 5
                """, (rs, n) -> new TopicActivity(rs.getString("topic_slug"), rs.getString("topic_name"),
                rs.getLong("attempts"), rs.getBigDecimal("average_score")), academyId, Timestamp.from(cutoff));

        MasteryTotals masteryTotals = masteryTotals(academyId);
        return new AnalyticsSummary(row.academyId(), row.academyCode(), windowDays,
                row.totalLearners(), row.activeLearners(), row.lessonsCompleted(),
                row.lessonViews(), row.lessonCompletionEvents(), row.reviewCompletions(),
                row.quizAttempts(), row.averageScore(), row.scoredAttempts(),
                row.questionsAnswered(), row.correctAnswers(),
                masteryTotals.assessedTopics(), masteryTotals.masteredTopics(), masteryTotals.reviewDueTopics(),
                MasteryRuleEngine.MODEL_VERSION, topics);
    }

    private MasteryTotals masteryTotals(UUID academyId) {
        List<MasteryEvidence> evidence = jdbc.query("""
                SELECT c.slug,
                    (SELECT COUNT(*) FROM quiz_attempt_answers aa
                     JOIN quiz_attempts qa ON qa.id=aa.attempt_id
                     JOIN quiz_attempt_questions aq ON aq.attempt_id=aa.attempt_id AND aq.position=aa.position
                     JOIN questions q ON q.id=aq.question_id
                     WHERE q.category_id=c.id AND qa.user_id=am.user_id AND qa.academy_id=a.id
                       AND qa.status='SUBMITTED' AND aa.is_correct IS NOT NULL) AS answers,
                    (SELECT COUNT(*) FROM quiz_attempt_answers aa
                     JOIN quiz_attempts qa ON qa.id=aa.attempt_id
                     JOIN quiz_attempt_questions aq ON aq.attempt_id=aa.attempt_id AND aq.position=aa.position
                     JOIN questions q ON q.id=aq.question_id
                     WHERE q.category_id=c.id AND qa.user_id=am.user_id AND qa.academy_id=a.id
                       AND qa.status='SUBMITTED' AND aa.is_correct=TRUE) AS correct,
                    (SELECT COUNT(DISTINCT lp.lesson_id) FROM learner_lesson_progress lp
                     JOIN lessons l ON l.id=lp.lesson_id
                     WHERE l.category_id=c.id AND lp.user_id=am.user_id
                       AND lp.status='COMPLETED' AND l.status='PUBLISHED') AS completed,
                    (SELECT COUNT(*) FROM lessons l
                     WHERE l.category_id=c.id AND l.status='PUBLISHED') AS available,
                    (SELECT MAX(qa.submitted_at) FROM quiz_attempts qa
                     JOIN questions q ON q.technology_id=qa.technology_id
                     WHERE q.category_id=c.id AND qa.user_id=am.user_id
                       AND qa.academy_id=a.id AND qa.status='SUBMITTED') AS last_demonstrated,
                    (SELECT (e.payload->>'confidencePercent')::integer
                     FROM learner_progress_events e
                     WHERE e.user_id=am.user_id AND e.academy_code=a.id::text
                       AND e.event_type='CONFIDENCE_RECORDED' AND e.payload->>'topicSlug'=c.slug
                     ORDER BY e.occurred_at DESC,e.event_id DESC LIMIT 1) AS confidence
                FROM academies a
                JOIN technologies t ON t.academy_id=a.id
                JOIN categories c ON c.technology_id=t.id
                JOIN academy_memberships am ON am.academy_id=a.id AND am.status='ACTIVE'
                JOIN users u ON u.id=am.user_id AND u.status='ACTIVE'
                JOIN user_roles ur ON ur.user_id=u.id
                JOIN roles r ON r.id=ur.role_id AND r.code='LEARNER'
                WHERE a.status='ACTIVE' AND a.id=?
                """, (rs, n) -> new MasteryEvidence(
                    rs.getString("slug"), rs.getInt("answers"), rs.getInt("correct"),
                    rs.getInt("completed"), rs.getInt("available"),
                    rs.getTimestamp("last_demonstrated") == null ? null
                            : rs.getTimestamp("last_demonstrated").toInstant(),
                    rs.getObject("confidence") == null ? 50 : rs.getInt("confidence")), academyId);

        long assessed = 0;
        long mastered = 0;
        long reviewDue = 0;
        Instant now = Instant.now();
        for (MasteryEvidence row : evidence) {
            if (row.answers() == 0) continue;
            assessed++;
            var result = mastery.evaluate(new MasteryRuleEngine.Evidence(
                    row.completed(), row.available(), row.correct(), row.answers(),
                    row.confidence(), row.lastDemonstratedAt()), now);
            if (result.band() == MasteryRuleEngine.Band.MASTERED) mastered++;
            if (result.reviewDue()) reviewDue++;
        }
        return new MasteryTotals(assessed, mastered, reviewDue);
    }

    private UUID primaryAcademyId(CurrentUser actor) {
        if (actor == null || actor.id() == null || !actor.permissions().contains("users.manage")) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Academy administrator permission is required");
        }
        return jdbc.query("""
                SELECT am.academy_id FROM academy_memberships am
                JOIN academies a ON a.id=am.academy_id
                WHERE am.user_id=? AND am.status='ACTIVE' AND am.is_default=TRUE AND a.status='ACTIVE'
                """, (rs, n) -> rs.getObject("academy_id", UUID.class), actor.id())
                .stream().findFirst().orElseThrow(() ->
                        new ResponseStatusException(HttpStatus.FORBIDDEN, "An active default academy membership is required"));
    }

    private record SummaryRow(UUID academyId, String academyCode, long totalLearners,
            long activeLearners, long lessonsCompleted, long lessonViews, long lessonCompletionEvents,
            long reviewCompletions, long quizAttempts, BigDecimal averageScore, long scoredAttempts,
            long questionsAnswered, long correctAnswers) {}
    private record MasteryEvidence(String topicSlug, int answers, int correct, int completed,
            int available, Instant lastDemonstratedAt, int confidence) {}
    private record MasteryTotals(long assessedTopics, long masteredTopics, long reviewDueTopics) {}

    public record AnalyticsSummary(UUID academyId, String academyCode, int windowDays,
            long totalLearners, long activeLearners, long lessonsCompleted,
            long lessonViews, long lessonCompletionEvents, long reviewCompletions,
            long quizAttempts, BigDecimal averageScorePercent, long scoredAttempts,
            long questionsAnswered, long correctAnswers,
            long masteryAssessedTopics, long masteredTopics, long reviewDueTopics,
            int masteryModelVersion, List<TopicActivity> topTopics) {}

    public record TopicActivity(String topicSlug, String topicName, long attempts,
            BigDecimal averageScorePercent) {}
}
