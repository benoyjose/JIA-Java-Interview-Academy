package com.jia.academy.learning.api;

import com.jia.academy.learning.service.StudyPlanService;
import com.jia.academy.learning.service.MasteryRuleEngine;
import com.jia.academy.learning.service.StudyPlanService.Task;
import com.jia.academy.security.CurrentUser;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@RestController
@RequestMapping("/api/v1/me/study-plan")
public class StudyPlanController {
    private final JdbcTemplate jdbc;
    private final StudyPlanService planner;

    public StudyPlanController(JdbcTemplate jdbc, StudyPlanService planner) {
        this.jdbc = jdbc;
        this.planner = planner;
    }

    @GetMapping
    public Map<String, Object> show(@AuthenticationPrincipal CurrentUser user,
                                    HttpServletRequest request,
                                    @RequestParam(defaultValue = "30") int dailyMinutes) {
        UUID academy = LearnerAcademyContext.resolve(user, request);
        if (dailyMinutes < 10 || dailyMinutes > 180)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "dailyMinutes must be between 10 and 180");

        GoalSettings goals = jdbc.query("""
                SELECT daily_goal_minutes,weekly_goal_days
                FROM learner_reminder_preferences WHERE user_id=?
                """, (rs, rowNum) -> new GoalSettings(
                    rs.getInt("daily_goal_minutes"), rs.getInt("weekly_goal_days")),
                user.id()).stream().findFirst().orElse(new GoalSettings(30, 5));
        // A zero daily goal means the learner has disabled the target; otherwise
        // keep the plan within both today's available time and the saved daily goal.
        int goalBudget = goals.dailyGoalMinutes() == 0
                ? dailyMinutes : Math.max(10, goals.dailyGoalMinutes());
        int effectiveBudget = Math.min(dailyMinutes, goalBudget);

        List<Task> candidates = new ArrayList<>();
        // Unlock the next eligible prerequisite before suggesting dependent lessons.
        // Only surface prerequisites that are still needed by an incomplete published lesson
        // and whose own prerequisites have already been completed.
        jdbc.query("""
            SELECT prerequisite.slug,prerequisite.title,prerequisite_category.slug topic_slug,
                   string_agg(DISTINCT dependent.slug, ',' ORDER BY dependent.slug) unlocks_lesson_slugs
            FROM lesson_prerequisites edge
            JOIN lessons dependent ON dependent.id=edge.lesson_id AND dependent.status='PUBLISHED'
            JOIN categories dependent_category ON dependent_category.id=dependent.category_id
            JOIN technologies technology ON technology.id=dependent_category.technology_id
            JOIN lessons prerequisite ON prerequisite.id=edge.prerequisite_lesson_id
                AND prerequisite.status='PUBLISHED'
            JOIN categories prerequisite_category ON prerequisite_category.id=prerequisite.category_id
            WHERE technology.academy_id=?
              AND NOT EXISTS (
                  SELECT 1 FROM learner_lesson_progress dependent_done
                  WHERE dependent_done.user_id=? AND dependent_done.lesson_id=dependent.id
                    AND dependent_done.status='COMPLETED'
              )
              AND NOT EXISTS (
                  SELECT 1 FROM learner_lesson_progress prerequisite_done
                  WHERE prerequisite_done.user_id=? AND prerequisite_done.lesson_id=prerequisite.id
                    AND prerequisite_done.status='COMPLETED'
              )
              AND NOT EXISTS (
                  SELECT 1 FROM lesson_prerequisites prerequisite_edge
                  WHERE prerequisite_edge.lesson_id=prerequisite.id
                    AND NOT EXISTS (
                        SELECT 1 FROM learner_lesson_progress parent_done
                        WHERE parent_done.user_id=? AND parent_done.lesson_id=prerequisite_edge.prerequisite_lesson_id
                          AND parent_done.status='COMPLETED'
                    )
              )
            GROUP BY prerequisite.slug,prerequisite.title,prerequisite_category.slug
            ORDER BY prerequisite.slug ASC LIMIT 25
            """, (RowCallbackHandler) rs -> candidates.add(new Task(
                "UNLOCK_PREREQUISITE", "Complete prerequisite: " + rs.getString("title"),
                rs.getString("slug"), rs.getString("topic_slug"), 15,
                "Required before one or more published lessons can be started", 120, null,
                "PREREQUISITE_REQUIRED",
                java.util.Arrays.stream(rs.getString("unlocks_lesson_slugs").split(",")).toList())),
            academy, user.id(), user.id(), user.id());
        // Due reviews are placed before routine continuation/practice. The server owns due dates.
        jdbc.query("""
            SELECT l.slug,l.title,c.slug topic_slug,s.due_at
            FROM learner_revision_schedules s
            JOIN lessons l ON l.id=s.lesson_id
            JOIN categories c ON c.id=l.category_id
            WHERE s.user_id=? AND s.academy_id=? AND s.due_at<=now()
              AND l.status='PUBLISHED'
              AND NOT EXISTS (
                  SELECT 1 FROM lesson_prerequisites lp
                  WHERE lp.lesson_id=l.id
                    AND NOT EXISTS (
                        SELECT 1 FROM learner_lesson_progress done
                        WHERE done.user_id=s.user_id AND done.lesson_id=lp.prerequisite_lesson_id
                          AND done.status='COMPLETED'
                    )
              )
            ORDER BY s.due_at ASC,l.slug ASC LIMIT 50
            """, (RowCallbackHandler) rs -> candidates.add(new Task("SPACED_REVIEW", "Review " + rs.getString("title"),
                rs.getString("slug"), rs.getString("topic_slug"), 10,
                "Scheduled review is due", 110, rs.getTimestamp("due_at").toInstant())), user.id(), academy);

        jdbc.query("""
            SELECT l.slug,l.title,p.progress_percent
            FROM learner_lesson_progress p JOIN lessons l ON l.id=p.lesson_id
            JOIN categories c ON c.id=l.category_id JOIN technologies t ON t.id=c.technology_id
            WHERE p.user_id=? AND t.academy_id=? AND l.status='PUBLISHED' AND p.progress_percent<100
              AND NOT EXISTS (
                  SELECT 1 FROM lesson_prerequisites lp
                  WHERE lp.lesson_id=l.id
                    AND NOT EXISTS (
                        SELECT 1 FROM learner_lesson_progress done
                        WHERE done.user_id=p.user_id AND done.lesson_id=lp.prerequisite_lesson_id
                          AND done.status='COMPLETED'
                    )
              )
            ORDER BY p.updated_at DESC,l.slug ASC LIMIT 100
            """, rs -> {
            double progress = rs.getBigDecimal("progress_percent").doubleValue();
            candidates.add(new Task("CONTINUE_LESSON", "Continue " + rs.getString("title"),
                rs.getString("slug"), null, 15,
                progress > 0 ? "Resume from " + Math.round(progress) + "% complete" : "Start a published lesson",
                25 + (int) Math.round(progress / 4)));
        }, user.id(), academy);

        jdbc.query("""
            SELECT c.slug,c.name,ROUND(AVG(CASE WHEN aa.is_correct THEN 100.0 ELSE 0.0 END)) AS accuracy
            FROM quiz_attempts a JOIN quiz_attempt_questions aq ON aq.attempt_id=a.id
            JOIN quiz_attempt_answers aa ON aa.attempt_id=aq.attempt_id AND aa.position=aq.position
            JOIN questions q ON q.id=aq.question_id JOIN categories c ON c.id=q.category_id
            WHERE a.user_id=? AND a.academy_id=? AND a.status='SUBMITTED'
            GROUP BY c.slug,c.name ORDER BY AVG(CASE WHEN aa.is_correct THEN 1.0 ELSE 0.0 END) ASC LIMIT 20
            """, rs -> {
            int accuracy = rs.getInt("accuracy");
            if (accuracy >= 80) return;
            candidates.add(new Task("PRACTICE_TOPIC", "Practice " + rs.getString("name"), null,
                rs.getString("slug"), 10, "Topic accuracy is " + accuracy + "%",
                StudyPlanService.topicPriority(accuracy)));
        }, user.id(), academy);

        // A first-time learner must receive a useful start rather than an empty plan.
        if (candidates.isEmpty()) {
            jdbc.query("""
                SELECT l.slug,l.title,c.slug topic_slug
                FROM lessons l JOIN categories c ON c.id=l.category_id
                JOIN technologies t ON t.id=c.technology_id
                WHERE t.academy_id=? AND l.status='PUBLISHED'
                  AND NOT EXISTS (
                      SELECT 1 FROM lesson_prerequisites lp
                      WHERE lp.lesson_id=l.id
                        AND NOT EXISTS (
                            SELECT 1 FROM learner_lesson_progress done
                            WHERE done.user_id=? AND done.lesson_id=lp.prerequisite_lesson_id
                              AND done.status='COMPLETED'
                        )
                  )
                  AND NOT EXISTS (
                      SELECT 1 FROM learner_lesson_progress completed
                      WHERE completed.user_id=? AND completed.lesson_id=l.id AND completed.status='COMPLETED'
                  )
                ORDER BY t.sort_order ASC,c.sort_order ASC,l.slug ASC LIMIT 5
                """, (RowCallbackHandler) rs -> candidates.add(new Task("START_LESSON", "Start " + rs.getString("title"),
                    rs.getString("slug"), rs.getString("topic_slug"), 15,
                    "Recommended starting point for a new learner", 50)), academy, user.id(), user.id());
        }

        // Fingerprint the published curriculum inputs that can change plan eligibility:
        // published lesson revisions and prerequisite edges. Historical plan responses can
        // therefore be interpreted against the exact curriculum snapshot used to generate them.
        String curriculumFingerprint = jdbc.queryForObject("""
                SELECT md5(
                    COALESCE((
                        SELECT string_agg(t.slug || ':' || t.sort_order || ':' || t.name || '/' ||
                                          c.slug || ':' || c.sort_order || ':' || c.name || '/' ||
                                          l.slug || ':' || COALESCE(r.revision_number, l.content_revision, 1)::text,
                                          '|' ORDER BY l.slug)
                        FROM lessons l
                        JOIN categories c ON c.id=l.category_id
                        JOIN technologies t ON t.id=c.technology_id
                        LEFT JOIN lesson_revisions r ON r.id=l.published_revision_id
                        WHERE t.academy_id=? AND l.status='PUBLISHED'
                    ), '') || '#' || COALESCE((
                        SELECT string_agg(child.slug || '>' || parent.slug, '|'
                                          ORDER BY child.slug,parent.slug)
                        FROM lesson_prerequisites lp
                        JOIN lessons child ON child.id=lp.lesson_id
                        JOIN categories cc ON cc.id=child.category_id
                        JOIN technologies tc ON tc.id=cc.technology_id
                        JOIN lessons parent ON parent.id=lp.prerequisite_lesson_id
                        WHERE tc.academy_id=? AND child.status='PUBLISHED' AND parent.status='PUBLISHED'
                    ), '')
                )
                """, String.class, academy, academy);

        return Map.ofEntries(
            Map.entry("academyId", academy.toString()),
            Map.entry("generatedAt", Instant.now()),
            Map.entry("dailyMinutes", effectiveBudget),
            Map.entry("planVersion", 3),
            Map.entry("masteryModelVersion", MasteryRuleEngine.MODEL_VERSION),
            Map.entry("curriculumFingerprint", curriculumFingerprint),
            Map.entry("curriculumPrerequisitesEnabled", true),
            Map.entry("availableMinutes", dailyMinutes),
            Map.entry("dailyGoalMinutes", goals.dailyGoalMinutes()),
            Map.entry("weeklyGoalDays", goals.weeklyGoalDays()),
            Map.entry("tasks", planner.allocate(candidates, effectiveBudget)));
    }

    private record GoalSettings(int dailyGoalMinutes, int weeklyGoalDays) {}
}
