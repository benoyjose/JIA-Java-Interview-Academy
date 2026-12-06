package com.jia.academy.learning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jia.academy.learning.service.LearningService;
import com.jia.academy.learning.service.ProgressEventService;
import com.jia.academy.content.service.CurriculumPrerequisiteAdminService;
import com.jia.academy.learning.service.StudyPlanService;
import com.jia.academy.learning.api.StudyPlanController;
import com.jia.academy.security.CurrentUser;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
class LearningServiceAcademyIsolationPostgresTest {
    private static final UUID JIA_ID = UUID.fromString("50000000-0000-0000-0000-000000000001");
    @Container
    private static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:18.7-alpine")
                    .withDatabaseName("jia_learning_scope_test")
                    .withUsername("jia")
                    .withPassword("jia_test_only");

    private static JdbcTemplate jdbc;
    private static LearningService learning;
    private static CurrentUser learner;
    private static UUID otherAcademyId;
    private static UUID otherLessonId;
    private static String otherLessonSlug;

    @BeforeAll
    static void migrateAndSeed() {
        Flyway.configure().dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration").load().migrate();
        jdbc = new JdbcTemplate(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
        learning = new LearningService(jdbc, new ObjectMapper());

        UUID userId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO users(id,name,email,password_hash,status)
                VALUES (?,'JIA Learner','jia-learner@example.test','test-hash','ACTIVE')
                """, userId);
        learner = new CurrentUser(userId, "JIA Learner", "jia-learner@example.test",
                List.of("LEARNER"), List.of(), List.of(JIA_ID));

        otherAcademyId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO academies(id,code,name,status)
                VALUES (?,'OTHER','Other Academy','ACTIVE')
                """, otherAcademyId);
        UUID technologyId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO technologies(id,academy_id,slug,name,sort_order,status)
                VALUES (?,?,'other-java','Other Java',1,'PUBLISHED')
                """, technologyId, otherAcademyId);
        UUID categoryId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO categories(id,technology_id,slug,name,sort_order,status)
                VALUES (?,?,'other-basics','Other Basics',1,'PUBLISHED')
                """, categoryId, technologyId);

        otherLessonId = UUID.randomUUID();
        UUID revisionId = UUID.randomUUID();
        otherLessonSlug = "other-academy-lesson";
        jdbc.update("""
                INSERT INTO lessons(id,category_id,slug,title,summary,difficulty,content_json,
                    content_revision,source_type,status)
                VALUES (?,?,?,'Other academy lesson',NULL,'BEGINNER','{}'::jsonb,1,'ADMIN_AUTHORED','DRAFT')
                """, otherLessonId, categoryId, otherLessonSlug);
        jdbc.update("""
                INSERT INTO lesson_revisions(id,lesson_id,revision_number,title,summary,difficulty,
                    content_json,source_type,changed_by,change_note)
                VALUES (?,?,1,'Other academy lesson',NULL,'BEGINNER','{}'::jsonb,'ADMIN_AUTHORED',?,'test')
                """, revisionId, otherLessonId, userId);
        jdbc.update("""
                UPDATE lessons SET status='PUBLISHED',published_revision_id=? WHERE id=?
                """, revisionId, otherLessonId);
    }

    @Test
    void learnerCannotUpdateProgressOrBookmarkAnotherAcademysLesson() {
        assertNotFound(() -> learning.updateProgress(learner, otherLessonSlug,
                new LearningService.ProgressRequest(1, BigDecimal.valueOf(20), null)));
        assertNotFound(() -> learning.bookmark(learner, otherLessonSlug));
    }

    @Test
    void learnerListsAndDiagnosticsExcludeOtherAcademyRecords() {
        jdbc.update("""
                INSERT INTO learner_lesson_progress(user_id,lesson_id,content_revision,status,
                    progress_percent,started_at,updated_at)
                VALUES (?,?,1,'IN_PROGRESS',20,now(),now())
                """, learner.id(), otherLessonId);
        jdbc.update("""
                INSERT INTO learner_bookmarks(user_id,lesson_id,created_at) VALUES (?,?,now())
                """, learner.id(), otherLessonId);

        assertThat(learning.progress(learner)).isEmpty();
        assertThat(learning.bookmarks(learner)).isEmpty();
        var diagnostics = learning.diagnostics(learner);
        assertThat(diagnostics.progressItems()).isZero();
        assertThat(diagnostics.bookmarkItems()).isZero();

        learning.removeBookmark(learner, otherLessonSlug);
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM learner_bookmarks WHERE user_id=? AND lesson_id=?
                """, Integer.class, learner.id(), otherLessonId)).isEqualTo(1);
    }

    @Test
    void progressUpdatesAreIdempotentMonotonicAndCompletionCannotRegress() {
        UUID technologyId = UUID.randomUUID();
        UUID categoryId = UUID.randomUUID();
        UUID lessonId = UUID.randomUUID();
        UUID revisionId = UUID.randomUUID();
        String slug = "progress-contract-" + UUID.randomUUID();
        jdbc.update("INSERT INTO technologies(id,academy_id,slug,name,sort_order,status) VALUES (?,?,'progress-tech','Progress Tech',2,'PUBLISHED')",
                technologyId, JIA_ID);
        jdbc.update("INSERT INTO categories(id,technology_id,slug,name,sort_order,status) VALUES (?,?,'progress-category','Progress Category',2,'PUBLISHED')",
                categoryId, technologyId);
        jdbc.update("""
                INSERT INTO lessons(id,category_id,slug,title,summary,difficulty,content_json,
                    content_revision,source_type,status)
                VALUES (?,?,?,'Progress contract',NULL,'BEGINNER','{}'::jsonb,1,'ADMIN_AUTHORED','DRAFT')
                """, lessonId, categoryId, slug);
        jdbc.update("""
                INSERT INTO lesson_revisions(id,lesson_id,revision_number,title,summary,difficulty,
                    content_json,source_type,changed_by,change_note)
                VALUES (?,?,1,'Progress contract',NULL,'BEGINNER','{}'::jsonb,'ADMIN_AUTHORED',?,'test')
                """, revisionId, lessonId, learner.id());
        jdbc.update("UPDATE lessons SET status='PUBLISHED',published_revision_id=? WHERE id=?", revisionId, lessonId);

        var partial = learning.updateProgress(learner, slug,
                new LearningService.ProgressRequest(1, BigDecimal.valueOf(45), null));
        var completed = learning.updateProgress(learner, slug,
                new LearningService.ProgressRequest(1, BigDecimal.valueOf(100), null));
        var stale = learning.updateProgress(learner, slug,
                new LearningService.ProgressRequest(1, BigDecimal.valueOf(20), null));

        assertThat(partial.progressPercent()).isEqualByComparingTo("45");
        assertThat(completed.status()).isEqualTo("COMPLETED");
        assertThat(stale.progressPercent()).isEqualByComparingTo("100");
        assertThat(stale.status()).isEqualTo("COMPLETED");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM learner_lesson_progress WHERE user_id=? AND lesson_id=?",
                Integer.class, learner.id(), lessonId)).isEqualTo(1);
    }


    @Test
    void confidenceEvidenceEventIsAcceptedByTheMigratedAppendOnlyLedger() {
        UUID eventId = UUID.randomUUID();
        int inserted = jdbc.update("""
                INSERT INTO learner_progress_events(event_id,user_id,academy_code,event_type,
                    schema_version,occurred_at,lesson_id,payload)
                VALUES (?,?,?,'CONFIDENCE_RECORDED',1,now(),NULL,
                    jsonb_build_object('topicSlug','java-basics','confidencePercent',75))
                """, eventId, learner.id(), JIA_ID.toString());
        assertThat(inserted).isEqualTo(1);
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM learner_progress_events
                WHERE user_id=? AND academy_code=? AND event_id=?
                  AND event_type='CONFIDENCE_RECORDED'
                """, Integer.class, learner.id(), JIA_ID.toString(), eventId)).isEqualTo(1);
    }


    @Test
    void progressEventAndBatchCannotWriteOutsideAuthenticatedAcademy() throws Exception {
        CurrentUser eventLearner = createLearner("academy-event-isolation");
        String slug = createPublishedLesson("academy-event-isolation");
        ProgressEventService events = new ProgressEventService(jdbc, new ObjectMapper());
        UUID eventId = UUID.randomUUID();
        var payload = new ObjectMapper().readTree("""
                {"contentRevision":1,"progressPercent":35}
                """);
        var request = new ProgressEventService.EventRequest(
                eventId, "LESSON_STARTED", Instant.now().minusSeconds(10), slug, payload);

        assertThatThrownBy(() -> events.append(eventLearner, otherAcademyId, request))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode().value()).isEqualTo(403));
        assertThatThrownBy(() -> events.appendBatch(eventLearner, otherAcademyId, List.of(request)))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode().value()).isEqualTo(403));

        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM learner_progress_events
                WHERE user_id=? AND event_id=?
                """, Integer.class, eventLearner.id(), eventId)).isZero();
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM learner_lesson_progress p
                JOIN lessons l ON l.id=p.lesson_id
                WHERE p.user_id=? AND l.slug=?
                """, Integer.class, eventLearner.id(), slug)).isZero();
    }

    @Test
    void progressEventProjectionIsStableForOutOfOrderDeliveryAndDuplicateSync() throws Exception {
        // Keep this projection fixture isolated from the shared learner used by the
        // academy-isolation assertions in this test class.
        CurrentUser eventLearner = createLearner("event-order");
        String slug = createPublishedLesson("event-order"); 
        ProgressEventService events = new ProgressEventService(jdbc, new ObjectMapper());
        Instant newerAt = Instant.now().minusSeconds(120);
        Instant olderAt = Instant.now().minusSeconds(240);
        UUID newerId = UUID.randomUUID();
        UUID olderId = UUID.randomUUID();
        var newerPayload = new ObjectMapper().readTree("""
                {"contentRevision":1,"progressPercent":80,"lastPosition":{"seconds":80}}
                """);
        var olderPayload = new ObjectMapper().readTree("""
                {"contentRevision":1,"progressPercent":30,"lastPosition":{"seconds":30}}
                """);

        var acceptedNewer = events.append(eventLearner, new ProgressEventService.EventRequest(
                newerId, "LESSON_STARTED", newerAt, slug, newerPayload));
        var acceptedOlder = events.append(eventLearner, new ProgressEventService.EventRequest(
                olderId, "LESSON_STARTED", olderAt, slug, olderPayload));
        var duplicateNewer = events.append(eventLearner, new ProgressEventService.EventRequest(
                newerId, "LESSON_STARTED", newerAt, slug, newerPayload));

        assertThat(acceptedNewer.status()).isEqualTo("ACCEPTED");
        assertThat(acceptedOlder.status()).isEqualTo("ACCEPTED");
        assertThat(duplicateNewer.status()).isEqualTo("DUPLICATE");
        assertThat(jdbc.queryForObject("""
                SELECT progress_percent FROM learner_lesson_progress p
                JOIN lessons l ON l.id=p.lesson_id
                WHERE p.user_id=? AND l.slug=?
                """, BigDecimal.class, eventLearner.id(), slug)).isEqualByComparingTo("80");
        assertThat(jdbc.queryForObject("""
                SELECT last_position_json->>'seconds' FROM learner_lesson_progress p
                JOIN lessons l ON l.id=p.lesson_id
                WHERE p.user_id=? AND l.slug=?
                """, String.class, eventLearner.id(), slug)).isEqualTo("80");
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM learner_progress_events e
                JOIN lessons l ON l.id=e.lesson_id
                WHERE e.user_id=? AND l.slug=?
                """, Integer.class, eventLearner.id(), slug)).isEqualTo(2);
    }

    @Test
    void bookmarkEventProjectionDoesNotResurrectStateFromOutOfOrderDelivery() throws Exception {
        CurrentUser eventLearner = createLearner("bookmark-event-order");
        String slug = createPublishedLesson("bookmark-event-order");
        ProgressEventService events = new ProgressEventService(jdbc, new ObjectMapper());
        Instant olderAt = Instant.now().minusSeconds(240);
        Instant newerAt = Instant.now().minusSeconds(120);
        UUID olderId = UUID.randomUUID();
        UUID newerId = UUID.randomUUID();
        var bookmarked = new ObjectMapper().readTree("{\"bookmarked\":true}");
        var unbookmarked = new ObjectMapper().readTree("{\"bookmarked\":false}");

        // Deliver the later unbookmark before the earlier bookmark.
        var newerReceipt = events.append(eventLearner, new ProgressEventService.EventRequest(
                newerId, "BOOKMARK_CHANGED", newerAt, slug, unbookmarked));
        var olderReceipt = events.append(eventLearner, new ProgressEventService.EventRequest(
                olderId, "BOOKMARK_CHANGED", olderAt, slug, bookmarked));

        assertThat(newerReceipt.status()).isEqualTo("ACCEPTED");
        assertThat(olderReceipt.status()).isEqualTo("ACCEPTED");
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM learner_bookmarks b
                JOIN lessons l ON l.id=b.lesson_id
                WHERE b.user_id=? AND l.slug=?
                """, Integer.class, eventLearner.id(), slug)).isZero();
        assertThat(jdbc.queryForObject("""
                SELECT is_bookmarked FROM learner_bookmark_projection p
                JOIN lessons l ON l.id=p.lesson_id
                WHERE p.user_id=? AND l.slug=?
                """, Boolean.class, eventLearner.id(), slug)).isFalse();

        // A later bookmark is applied; a delayed older unbookmark cannot undo it.
        UUID latestId = UUID.randomUUID();
        Instant latestAt = newerAt.plusSeconds(60);
        events.append(eventLearner, new ProgressEventService.EventRequest(
                latestId, "BOOKMARK_CHANGED", latestAt, slug, bookmarked));
        events.append(eventLearner, new ProgressEventService.EventRequest(
                UUID.randomUUID(), "BOOKMARK_CHANGED", newerAt.plusSeconds(30), slug, unbookmarked));
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM learner_bookmarks b
                JOIN lessons l ON l.id=b.lesson_id
                WHERE b.user_id=? AND l.slug=?
                """, Integer.class, eventLearner.id(), slug)).isEqualTo(1);
        assertThat(jdbc.queryForObject("""
                SELECT projection_event_id FROM learner_bookmark_projection p
                JOIN lessons l ON l.id=p.lesson_id
                WHERE p.user_id=? AND l.slug=?
                """, UUID.class, eventLearner.id(), slug)).isEqualTo(latestId);
    }

    @Test
    void freshLearnerReceivesAValidPrerequisiteAwareStartingPlan() {
        CurrentUser freshLearner = createLearner("fresh-plan");
        String prerequisiteSlug = createPublishedLesson("fresh-plan-prerequisite");
        String dependentSlug = createPublishedLesson("fresh-plan-dependent");
        UUID prerequisiteId = jdbc.queryForObject("SELECT id FROM lessons WHERE slug=?", UUID.class, prerequisiteSlug);
        UUID dependentId = jdbc.queryForObject("SELECT id FROM lessons WHERE slug=?", UUID.class, dependentSlug);
        jdbc.update("""
                UPDATE technologies SET sort_order=0
                WHERE id IN (
                    SELECT c.technology_id FROM categories c
                    JOIN lessons l ON l.category_id=c.id WHERE l.id IN (?,?)
                )
                """, prerequisiteId, dependentId);
        jdbc.update("""
                UPDATE categories SET sort_order=0 WHERE id IN (
                    SELECT category_id FROM lessons WHERE id IN (?,?)
                )
                """, prerequisiteId, dependentId);
        jdbc.update("INSERT INTO lesson_prerequisites(lesson_id,prerequisite_lesson_id) VALUES (?,?)",
                dependentId, prerequisiteId);

        var controller = new StudyPlanController(jdbc, new StudyPlanService());
        var response = controller.show(freshLearner, null, 30);
        @SuppressWarnings("unchecked")
        var tasks = (List<StudyPlanService.Task>) response.get("tasks");

        assertThat(response).containsKeys("academyId", "generatedAt", "planVersion",
                "masteryModelVersion", "curriculumFingerprint");
        assertThat(response.get("planVersion")).isEqualTo(3);
        assertThat(response.get("masteryModelVersion")).isEqualTo(1);
        String initialFingerprint = (String) response.get("curriculumFingerprint");
        assertThat(initialFingerprint).matches("[a-f0-9]{32}");
        assertThat(tasks).anySatisfy(task -> {
            assertThat(task.lessonSlug()).isEqualTo(prerequisiteSlug);
            assertThat(task.reasonCode()).isEqualTo("PREREQUISITE_REQUIRED");
            assertThat(task.unlocksLessonSlugs()).contains(dependentSlug);
        });
        assertThat(tasks).noneSatisfy(task -> assertThat(task.lessonSlug()).isEqualTo(dependentSlug));

        var repeatedResponse = controller.show(freshLearner, null, 30);
        assertThat(repeatedResponse.get("curriculumFingerprint")).isEqualTo(initialFingerprint);

        jdbc.update("""
                INSERT INTO learner_lesson_progress(user_id,lesson_id,content_revision,status,
                    progress_percent,started_at,completed_at,updated_at)
                VALUES (?,?,1,'COMPLETED',100,now(),now(),now())
                """, freshLearner.id(), prerequisiteId);
        var unlockedResponse = controller.show(freshLearner, null, 30);
        @SuppressWarnings("unchecked")
        var unlockedTasks = (List<StudyPlanService.Task>) unlockedResponse.get("tasks");
        assertThat(unlockedTasks).anySatisfy(task -> {
            assertThat(task.kind()).isEqualTo("START_LESSON");
            assertThat(task.lessonSlug()).isEqualTo(dependentSlug);
        });
        assertThat(unlockedTasks).noneSatisfy(task -> assertThat(task.lessonSlug()).isEqualTo(prerequisiteSlug));

        createPublishedLesson("fresh-plan-curriculum-change");
        var changedResponse = controller.show(freshLearner, null, 30);
        assertThat(changedResponse.get("curriculumFingerprint")).isNotEqualTo(initialFingerprint);
    }

    @Test
    void studyPlanCombinesAvailableTimeWithSavedDailyAndWeeklyGoals() {
        CurrentUser goalLearner = createLearner("goal-limited-plan");
        jdbc.update("""
                INSERT INTO learner_reminder_preferences(
                    user_id,enabled,timezone,reminder_time,daily_goal_minutes,weekly_goal_days)
                VALUES (?,false,'Asia/Kolkata','19:00',20,4)
                """, goalLearner.id());

        var controller = new StudyPlanController(jdbc, new StudyPlanService());
        var limited = controller.show(goalLearner, null, 60);
        assertThat(limited.get("availableMinutes")).isEqualTo(60);
        assertThat(limited.get("dailyGoalMinutes")).isEqualTo(20);
        assertThat(limited.get("weeklyGoalDays")).isEqualTo(4);
        assertThat(limited.get("dailyMinutes")).isEqualTo(20);

        jdbc.update("UPDATE learner_reminder_preferences SET daily_goal_minutes=5 WHERE user_id=?",
                goalLearner.id());
        var fiveMinutePlan = controller.show(goalLearner, null, 60);
        assertThat(fiveMinutePlan.get("dailyMinutes")).isEqualTo(5);

        jdbc.update("UPDATE learner_reminder_preferences SET daily_goal_minutes=0 WHERE user_id=?",
                goalLearner.id());
        var uncapped = controller.show(goalLearner, null, 60);
        assertThat(uncapped.get("dailyGoalMinutes")).isEqualTo(0);
        assertThat(uncapped.get("dailyMinutes")).isEqualTo(60);
    }

    @Test
    void learnerWithPartialHistoryReceivesAnExplainableContinuationTask() {
        CurrentUser returningLearner = createLearner("partial-plan");
        String slug = createPublishedLesson("partial-plan");
        UUID lessonId = jdbc.queryForObject("SELECT id FROM lessons WHERE slug=?", UUID.class, slug);
        jdbc.update("""
                INSERT INTO learner_lesson_progress(user_id,lesson_id,content_revision,status,
                    progress_percent,started_at,updated_at)
                VALUES (?,?,1,'IN_PROGRESS',35,now(),now())
                """, returningLearner.id(), lessonId);

        var response = new StudyPlanController(jdbc, new StudyPlanService())
                .show(returningLearner, null, 30);
        @SuppressWarnings("unchecked")
        var tasks = (List<StudyPlanService.Task>) response.get("tasks");

        assertThat(tasks).anySatisfy(task -> {
            assertThat(task.kind()).isEqualTo("CONTINUE_LESSON");
            assertThat(task.lessonSlug()).isEqualTo(slug);
            assertThat(task.reason()).contains("35% complete");
        });
    }

    @Test
    void learnerWithWeakQuizEvidenceReceivesAnExplainableTopicPracticeTask() {
        CurrentUser quizLearner = createLearner("weak-topic");
        String slug = createPublishedLesson("weak-topic");
        UUID lessonId = jdbc.queryForObject("SELECT id FROM lessons WHERE slug=?", UUID.class, slug);
        UUID categoryId = jdbc.queryForObject("""
                SELECT c.id FROM categories c JOIN lessons l ON l.category_id=c.id WHERE l.id=?
                """, UUID.class, lessonId);
        UUID technologyId = jdbc.queryForObject("""
                SELECT t.id FROM technologies t JOIN categories c ON c.technology_id=t.id WHERE c.id=?
                """, UUID.class, categoryId);
        UUID questionId = UUID.randomUUID();
        UUID revisionId = UUID.randomUUID();
        UUID attemptId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO questions(id,academy_id,technology_id,category_id,question_type,difficulty,status)
                VALUES (?, ?, ?, ?,'SINGLE_SELECT','BEGINNER','PUBLISHED')
                """, questionId, JIA_ID, technologyId, categoryId);
        jdbc.update("""
                INSERT INTO question_revisions(id,question_id,revision_number,prompt_json,answer_json,
                    explanation,source_type)
                VALUES (?, ?,1,'{"prompt":"Weak topic fixture"}'::jsonb,'{"correct":"A"}'::jsonb,
                    'Fixture','ADMIN_AUTHORED')
                """, revisionId, questionId);
        jdbc.update("""
                INSERT INTO quiz_attempts(id,user_id,academy_id,technology_id,category_id,difficulty,mode,status,
                    question_count,correct_count,score_percent,started_at,submitted_at)
                VALUES (?, ?, ?, ?, ?,'BEGINNER','PRACTICE','SUBMITTED',1,0,0,now(),now())
                """, attemptId, quizLearner.id(), JIA_ID, technologyId, categoryId);
        jdbc.update("""
                INSERT INTO quiz_attempt_questions(attempt_id,question_id,question_revision_id,position)
                VALUES (?, ?, ?,1)
                """, attemptId, questionId, revisionId);
        jdbc.update("""
                INSERT INTO quiz_attempt_answers(attempt_id,position,response_json,is_correct,marks_awarded,answered_at)
                VALUES (?,1,'{"answer":"B"}'::jsonb,FALSE,0,now())
                """, attemptId);

        var response = new StudyPlanController(jdbc, new StudyPlanService())
                .show(quizLearner, null, 30);
        @SuppressWarnings("unchecked")
        var tasks = (List<StudyPlanService.Task>) response.get("tasks");

        assertThat(tasks).anySatisfy(task -> {
            assertThat(task.kind()).isEqualTo("PRACTICE_TOPIC");
            assertThat(task.topicSlug()).isNotNull();
            assertThat(task.reason()).contains("accuracy is 0%");
        });
    }

    @Test
    void learnerWithOverdueReviewReceivesAReviewTaskBeforeNewContent() {
        CurrentUser reviewLearner = createLearner("due-review");
        String slug = createPublishedLesson("due-review");
        UUID lessonId = jdbc.queryForObject("SELECT id FROM lessons WHERE slug=?", UUID.class, slug);
        jdbc.update("""
                INSERT INTO learner_revision_schedules(user_id,academy_id,lesson_id,stage,due_at)
                VALUES (?, ?, ?,1,now()-interval '2 days')
                """, reviewLearner.id(), JIA_ID, lessonId);

        var response = new StudyPlanController(jdbc, new StudyPlanService())
                .show(reviewLearner, null, 30);
        @SuppressWarnings("unchecked")
        var tasks = (List<StudyPlanService.Task>) response.get("tasks");

        assertThat(tasks).anySatisfy(task -> {
            assertThat(task.kind()).isEqualTo("SPACED_REVIEW");
            assertThat(task.lessonSlug()).isEqualTo(slug);
            assertThat(task.reason()).contains("review is due");
            assertThat(task.dueAt()).isNotNull();
        });
    }

    @Test
    void batchProgressIngestionReturnsExactReceiptsAndIsIdempotent() throws Exception {
        CurrentUser batchLearner = createLearner("batch-progress");
        String slug = createPublishedLesson("batch-progress");
        ProgressEventService events = new ProgressEventService(jdbc, new ObjectMapper());
        UUID eventId = UUID.randomUUID();
        Instant occurredAt = Instant.now().minusSeconds(30);
        var payload = new ObjectMapper().readTree("""
                {"contentRevision":1,"progressPercent":55,"lastPosition":{"seconds":55}}
                """);
        var event = new ProgressEventService.EventRequest(
                eventId, "LESSON_STARTED", occurredAt, slug, payload);

        var first = events.appendBatch(batchLearner, List.of(event, event));
        var retry = events.appendBatch(batchLearner, List.of(event));

        assertThat(first.acceptedCount()).isEqualTo(1);
        assertThat(first.duplicateCount()).isEqualTo(1);
        assertThat(first.events()).extracting(ProgressEventService.EventReceipt::status)
                .containsExactly("ACCEPTED", "DUPLICATE");
        assertThat(retry.acceptedCount()).isZero();
        assertThat(retry.duplicateCount()).isEqualTo(1);
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM learner_progress_events
                WHERE user_id=? AND academy_code=? AND event_id=?
                """, Integer.class, batchLearner.id(), JIA_ID.toString(), eventId)).isEqualTo(1);
    }

    @Test
    void concurrentIdenticalProgressRetriesProduceOneAcceptanceAndOneDuplicate() throws Exception {
        CurrentUser concurrentLearner = createLearner("concurrent-progress");
        String slug = createPublishedLesson("concurrent-progress");
        ProgressEventService events = new ProgressEventService(jdbc, new ObjectMapper());
        UUID eventId = UUID.randomUUID();
        Instant occurredAt = Instant.now().minusSeconds(15);
        var payload = new ObjectMapper().readTree("""
                {"contentRevision":1,"progressPercent":72,"lastPosition":{"seconds":72}}
                """);
        var event = new ProgressEventService.EventRequest(
                eventId, "LESSON_STARTED", occurredAt, slug, payload);
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            java.util.concurrent.Callable<String> retry = () -> {
                ready.countDown();
                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Concurrent retry barrier timed out");
                }
                TransactionTemplate transaction = new TransactionTemplate(
                        new DataSourceTransactionManager(jdbc.getDataSource()));
                return transaction.execute(status -> events.append(concurrentLearner, event)).status();
            };
            var first = executor.submit(retry);
            var second = executor.submit(retry);
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            var dispositions = List.of(first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS));
            assertThat(dispositions).containsExactlyInAnyOrder("ACCEPTED", "DUPLICATE");
            assertThat(jdbc.queryForObject("""
                    SELECT COUNT(*) FROM learner_progress_events
                    WHERE user_id=? AND academy_code=? AND event_id=?
                    """, Integer.class, concurrentLearner.id(), JIA_ID.toString(), eventId)).isEqualTo(1);
            assertThat(jdbc.queryForObject("""
                    SELECT COUNT(*) FROM learner_lesson_progress p
                    JOIN lessons l ON l.id=p.lesson_id
                    WHERE p.user_id=? AND l.slug=?
                    """, Integer.class, concurrentLearner.id(), slug)).isEqualTo(1);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void invalidEventRollsBackEveryEarlierInsertInTheSameBatch() throws Exception {
        CurrentUser batchLearner = createLearner("batch-rollback");
        String slug = createPublishedLesson("batch-rollback");
        ProgressEventService events = new ProgressEventService(jdbc, new ObjectMapper());
        UUID firstId = UUID.randomUUID();
        var validPayload = new ObjectMapper().readTree("""
                {"contentRevision":1,"progressPercent":25}
                """);
        var valid = new ProgressEventService.EventRequest(
                firstId, "LESSON_STARTED", Instant.now().minusSeconds(20), slug, validPayload);
        var invalid = new ProgressEventService.EventRequest(
                UUID.randomUUID(), null, Instant.now().minusSeconds(10), slug, validPayload);

        TransactionTemplate transaction = new TransactionTemplate(
                new DataSourceTransactionManager(jdbc.getDataSource()));
        assertThatThrownBy(() -> transaction.execute(status ->
                events.appendBatch(batchLearner, List.of(valid, invalid))))
                .isInstanceOf(ResponseStatusException.class);
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM learner_progress_events WHERE user_id=?
                """, Integer.class, batchLearner.id())).isZero();
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM learner_lesson_progress p
                JOIN lessons l ON l.id=p.lesson_id
                WHERE p.user_id=? AND l.slug=?
                """, Integer.class, batchLearner.id(), slug)).isZero();
    }

    @Test
    void progressHistoryUsesStableCursorPaginationAndAcademyScopedFiltering() throws Exception {
        CurrentUser historyLearner = createLearner("progress-history");
        ProgressEventService events = new ProgressEventService(jdbc, new ObjectMapper());
        Instant base = Instant.now().minusSeconds(300);
        UUID oldestId = UUID.randomUUID();
        UUID middleId = UUID.randomUUID();
        UUID newestId = UUID.randomUUID();

        events.appendBatch(historyLearner, List.of(
                new ProgressEventService.EventRequest(oldestId, "QUESTION_ANSWERED",
                        base, null, new ObjectMapper().readTree("{\"questionId\":\"q-old\"}")),
                new ProgressEventService.EventRequest(middleId, "QUIZ_SUBMITTED",
                        base.plusSeconds(1), null, new ObjectMapper().readTree("{\"attemptId\":\"a-1\"}")),
                new ProgressEventService.EventRequest(newestId, "QUESTION_ANSWERED",
                        base.plusSeconds(2), null, new ObjectMapper().readTree("{\"questionId\":\"q-new\"}"))
        ));

        var firstPage = events.history(historyLearner, JIA_ID, 2, null, null);
        assertThat(firstPage.items()).extracting(ProgressEventService.HistoryItem::eventId)
                .containsExactly(newestId, middleId);
        assertThat(firstPage.nextCursor()).isNotBlank();
        assertThat(firstPage.pageSize()).isEqualTo(2);
        assertThat(firstPage.summary()).anySatisfy(count -> {
            assertThat(count.eventType()).isEqualTo("QUESTION_ANSWERED");
            assertThat(count.count()).isEqualTo(2);
        });

        var secondPage = events.history(historyLearner, JIA_ID, 2, firstPage.nextCursor(), null);
        assertThat(secondPage.items()).extracting(ProgressEventService.HistoryItem::eventId)
                .containsExactly(oldestId);
        assertThat(secondPage.nextCursor()).isNull();

        var filtered = events.history(historyLearner, JIA_ID, 10, null, "question_answered");
        assertThat(filtered.items()).extracting(ProgressEventService.HistoryItem::eventId)
                .containsExactly(newestId, oldestId);
    }

    @Test
    void progressHistoryRejectsMalformedCursorsAndCrossAcademyReads() {
        CurrentUser historyLearner = createLearner("progress-history-scope");
        ProgressEventService events = new ProgressEventService(jdbc, new ObjectMapper());

        assertThatThrownBy(() -> events.history(historyLearner, JIA_ID, 20, "not-a-valid-cursor", null))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> events.history(historyLearner, otherAcademyId, 20, null, null))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> events.history(historyLearner, JIA_ID, 20, null, "UNKNOWN_EVENT"))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void curriculumAdminCanReplacePrerequisitesAndAuditTheChange() {
        CurrentUser baseActor = createLearner("curriculum-admin");
        CurrentUser admin = new CurrentUser(baseActor.id(), baseActor.name(), baseActor.email(),
                List.of("ADMIN"), List.of("content.create"), List.of(JIA_ID));
        String prerequisiteSlug = createPublishedLesson("admin-prerequisite");
        String dependentSlug = createPublishedLesson("admin-dependent");
        UUID prerequisiteId = jdbc.queryForObject("SELECT id FROM lessons WHERE slug=?", UUID.class, prerequisiteSlug);
        UUID dependentId = jdbc.queryForObject("SELECT id FROM lessons WHERE slug=?", UUID.class, dependentSlug);
        CurriculumPrerequisiteAdminService service = new CurriculumPrerequisiteAdminService(jdbc);

        try {
            var saved = service.replace(dependentId, List.of(prerequisiteId), admin);

            assertThat(saved).hasSize(1);
            assertThat(saved.getFirst().slug()).isEqualTo(prerequisiteSlug);
            assertThat(service.get(dependentId, admin)).extracting(
                    CurriculumPrerequisiteAdminService.PrerequisiteItem::id).containsExactly(prerequisiteId);
            assertThat(jdbc.queryForObject("""
                    SELECT COUNT(*) FROM audit_events
                    WHERE actor_user_id=? AND action='CURRICULUM_PREREQUISITES_UPDATED' AND entity_id=?
                    """, Integer.class, admin.id(), dependentId)).isEqualTo(1);
        } finally {
            jdbc.update("DELETE FROM lesson_prerequisites WHERE lesson_id=? OR prerequisite_lesson_id=?",
                    dependentId, dependentId);
            deletePublishedLesson(dependentSlug);
            deletePublishedLesson(prerequisiteSlug);
        }
    }

    @Test
    void curriculumAdminRejectsSelfDuplicateCrossAcademyAndCyclicPrerequisites() {
        CurrentUser baseActor = createLearner("curriculum-admin-validation");
        CurrentUser admin = new CurrentUser(baseActor.id(), baseActor.name(), baseActor.email(),
                List.of("ADMIN"), List.of("content.create"), List.of(JIA_ID));
        String firstSlug = createPublishedLesson("admin-cycle-first");
        String secondSlug = createPublishedLesson("admin-cycle-second");
        UUID firstId = jdbc.queryForObject("SELECT id FROM lessons WHERE slug=?", UUID.class, firstSlug);
        UUID secondId = jdbc.queryForObject("SELECT id FROM lessons WHERE slug=?", UUID.class, secondSlug);
        CurriculumPrerequisiteAdminService service = new CurriculumPrerequisiteAdminService(jdbc);

        try {
            assertStatus(400, () -> service.replace(firstId, List.of(firstId), admin));
            assertStatus(400, () -> service.replace(firstId, List.of(secondId, secondId), admin));
            assertStatus(400, () -> service.replace(firstId, List.of(otherLessonId), admin));

            service.replace(firstId, List.of(secondId), admin);
            assertStatus(409, () -> service.replace(secondId, List.of(firstId), admin));
            assertThat(service.get(secondId, admin)).isEmpty();
        } finally {
            jdbc.update("DELETE FROM lesson_prerequisites WHERE lesson_id IN (?,?) OR prerequisite_lesson_id IN (?,?)",
                    firstId, secondId, firstId, secondId);
            deletePublishedLesson(firstSlug);
            deletePublishedLesson(secondSlug);
        }
    }

    private void deletePublishedLesson(String slug) {
        UUID lessonId = jdbc.queryForObject("SELECT id FROM lessons WHERE slug=?", UUID.class, slug);
        UUID categoryId = jdbc.queryForObject("SELECT category_id FROM lessons WHERE id=?", UUID.class, lessonId);
        UUID technologyId = jdbc.queryForObject("SELECT technology_id FROM categories WHERE id=?", UUID.class, categoryId);
        jdbc.update("UPDATE lessons SET published_revision_id=NULL WHERE id=?", lessonId);
        jdbc.update("DELETE FROM lesson_revisions WHERE lesson_id=?", lessonId);
        jdbc.update("DELETE FROM lessons WHERE id=?", lessonId);
        jdbc.update("DELETE FROM categories WHERE id=?", categoryId);
        jdbc.update("DELETE FROM technologies WHERE id=?", technologyId);
    }

    private CurrentUser createLearner(String prefix) {
        UUID userId = UUID.randomUUID();
        String email = prefix + "-" + userId + "@example.test";
        jdbc.update("""
                INSERT INTO users(id,name,email,password_hash,status)
                VALUES (?,? ,?,'test-hash','ACTIVE')
                """, userId, prefix, email);
        return new CurrentUser(userId, prefix, email, List.of("LEARNER"), List.of(), List.of(JIA_ID));
    }

    private String createPublishedLesson(String prefix) {
        UUID technologyId = UUID.randomUUID();
        UUID categoryId = UUID.randomUUID();
        UUID lessonId = UUID.randomUUID();
        UUID revisionId = UUID.randomUUID();
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String technologySlug = prefix + "-tech-" + suffix;
        String categorySlug = prefix + "-topic-" + suffix;
        String slug = prefix + "-lesson-" + suffix;
        jdbc.update("""
                INSERT INTO technologies(id,academy_id,slug,name,sort_order,status)
                VALUES (?,?,?,? ,20,'PUBLISHED')
                """, technologyId, JIA_ID, technologySlug, prefix + " technology");
        jdbc.update("""
                INSERT INTO categories(id,technology_id,slug,name,sort_order,status)
                VALUES (?,?,?,? ,20,'PUBLISHED')
                """, categoryId, technologyId, categorySlug, prefix + " topic");
        jdbc.update("""
                INSERT INTO lessons(id,category_id,slug,title,summary,difficulty,content_json,
                    content_revision,source_type,status)
                VALUES (?,?,?,? ,NULL,'BEGINNER','{}'::jsonb,1,'ADMIN_AUTHORED','DRAFT')
                """, lessonId, categoryId, slug, prefix + " lesson");
        jdbc.update("""
                INSERT INTO lesson_revisions(id,lesson_id,revision_number,title,summary,difficulty,
                    content_json,source_type,changed_by,change_note)
                VALUES (?,?,1,? ,NULL,'BEGINNER','{}'::jsonb,'ADMIN_AUTHORED',?,'M1 integration test')
                """, revisionId, lessonId, prefix + " lesson", learner.id());
        jdbc.update("UPDATE lessons SET status='PUBLISHED',published_revision_id=? WHERE id=?",
                revisionId, lessonId);
        return slug;
    }

    private static void assertStatus(int status, Runnable action) {
        assertThatThrownBy(action::run)
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode().value())
                        .isEqualTo(status));
    }

    private static void assertNotFound(Runnable action) {
        assertThatThrownBy(action::run)
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode().value())
                        .isEqualTo(404));
    }

    @Test
    void progressBatchRollsBackLedgerAndProjectionWhenAnyEventIsRejected() throws Exception {
        CurrentUser eventLearner = createLearner("batch-rollback");
        String slug = createPublishedLesson("batch-rollback");
        try {
            ProgressEventService events = new ProgressEventService(jdbc, new ObjectMapper());
            UUID acceptedFirst = UUID.randomUUID();
            UUID rejectedSecond = UUID.randomUUID();
            var payload = new ObjectMapper().readTree("""
                    {"contentRevision":1,"progressPercent":55,"lastPosition":{"seconds":55}}
                    """);
            var batch = List.of(
                    new ProgressEventService.EventRequest(acceptedFirst, "LESSON_STARTED",
                            Instant.now().minusSeconds(30), slug, payload),
                    new ProgressEventService.EventRequest(rejectedSecond, "LESSON_STARTED",
                            Instant.now().minusSeconds(20), "missing-published-lesson", payload));

            var transaction = new TransactionTemplate(new DataSourceTransactionManager(jdbc.getDataSource()));
            assertThatThrownBy(() -> transaction.execute(status ->
                    events.appendBatch(eventLearner, JIA_ID, batch)))
                    .isInstanceOf(ResponseStatusException.class);

            assertThat(jdbc.queryForObject("""
                    SELECT COUNT(*) FROM learner_progress_events
                    WHERE user_id=? AND academy_code=?
                    """, Integer.class, eventLearner.id(), JIA_ID.toString())).isZero();
            assertThat(jdbc.queryForObject("""
                    SELECT COUNT(*) FROM learner_lesson_progress p
                    JOIN lessons l ON l.id=p.lesson_id
                    WHERE p.user_id=? AND l.slug=?
                    """, Integer.class, eventLearner.id(), slug)).isZero();
        } finally {
            deletePublishedLesson(slug);
        }
    }

    @Test
    void concurrentIdenticalProgressDeliveryCreatesOneLedgerRowAndOneDuplicateReceipt() throws Exception {
        CurrentUser eventLearner = createLearner("concurrent-progress");
        String slug = createPublishedLesson("concurrent-progress");
        var executor = Executors.newFixedThreadPool(2);
        try {
            ProgressEventService events = new ProgressEventService(jdbc, new ObjectMapper());
            UUID eventId = UUID.randomUUID();
            Instant occurredAt = Instant.now().minusSeconds(10);
            var payload = new ObjectMapper().readTree("""
                    {"contentRevision":1,"progressPercent":65,"lastPosition":{"seconds":65}}
                    """);
            var request = new ProgressEventService.EventRequest(
                    eventId, "LESSON_STARTED", occurredAt, slug, payload);
            var start = new CountDownLatch(1);
            var transaction = new TransactionTemplate(new DataSourceTransactionManager(jdbc.getDataSource()));
            var first = executor.submit(() -> {
                start.await();
                return transaction.execute(status -> events.append(eventLearner, JIA_ID, request)).status();
            });
            var second = executor.submit(() -> {
                start.await();
                return transaction.execute(status -> events.append(eventLearner, JIA_ID, request)).status();
            });
            start.countDown();

            assertThat(List.of(first.get(20, TimeUnit.SECONDS), second.get(20, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder("ACCEPTED", "DUPLICATE");
            assertThat(jdbc.queryForObject("""
                    SELECT COUNT(*) FROM learner_progress_events
                    WHERE user_id=? AND academy_code=? AND event_id=?
                    """, Integer.class, eventLearner.id(), JIA_ID.toString(), eventId)).isEqualTo(1);
            assertThat(jdbc.queryForObject("""
                    SELECT COUNT(*) FROM learner_lesson_progress p
                    JOIN lessons l ON l.id=p.lesson_id
                    WHERE p.user_id=? AND l.slug=?
                    """, Integer.class, eventLearner.id(), slug)).isEqualTo(1);
        } finally {
            executor.shutdownNow();
            deletePublishedLesson(slug);
        }
    }

}
