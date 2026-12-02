package com.jia.academy.learning.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.jia.academy.security.CurrentUser;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
class LearnerCommitmentPostgresIntegrationTest {
    private static final UUID JIA_ID = UUID.fromString("50000000-0000-0000-0000-000000000001");
    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:18.7-alpine")
            .withDatabaseName("jia_commitment_test").withUsername("jia").withPassword("jia_test_only");
    private static JdbcTemplate jdbc;

    @BeforeAll
    static void migrate() {
        Flyway.configure().dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration").load().migrate();
        jdbc = new JdbcTemplate(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
    }

    @Test
    void localDateAndWeekAreCalculatedInTheLearnersTimezoneAcrossDst() {
        CurrentUser learner = createLearner("dst");
        savePreferences(learner.id(), 45, 4);
        var controller = new LearnerCommitmentController(jdbc,
                Clock.fixed(Instant.parse("2026-03-08T07:30:00Z"), ZoneOffset.UTC));

        Map<String, Object> result = controller.show(learner, "America/New_York", null);

        assertThat(result.get("date")).isEqualTo(LocalDate.parse("2026-03-08"));
        assertThat(result.get("timezone")).isEqualTo("America/New_York");
        assertThat(result.get("goalMinutes")).isEqualTo(45);
        assertThat(result.get("weeklyGoalDays")).isEqualTo(4);
        assertThat(result.get("completedStudyDays")).isEqualTo(0);
        assertThat(result.get("weeklyGoalMet")).isEqualTo(false);
    }

    @Test
    void repeatedSessionIdDoesNotDoubleCountAndWeeklyGoalCountsDistinctLocalDays() {
        CurrentUser learner = createLearner("weekly");
        savePreferences(learner.id(), 30, 3);
        LocalDate today = LocalDate.parse("2026-12-02");
        jdbc.update("""
                INSERT INTO learner_daily_commitments(
                    id,user_id,local_date,timezone,goal_minutes,completed_minutes,sessions_completed)
                VALUES (?,?,?,'UTC',30,30,1),(?,?,?,'UTC',30,30,1)
                """, UUID.randomUUID(), learner.id(), today.minusDays(1),
                UUID.randomUUID(), learner.id(), today.minusDays(2));
        var controller = new LearnerCommitmentController(jdbc,
                Clock.fixed(Instant.parse("2026-12-02T12:00:00Z"), ZoneOffset.UTC));
        UUID sessionId = UUID.randomUUID();

        Map<String, Object> first = controller.record(learner,
                new LearnerCommitmentController.RecordSessionRequest("UTC", 30, sessionId, null));
        Map<String, Object> replay = controller.record(learner,
                new LearnerCommitmentController.RecordSessionRequest("UTC", 30, sessionId, null));

        assertThat(first.get("completedMinutes")).isEqualTo(30);
        assertThat(replay.get("completedMinutes")).isEqualTo(30);
        assertThat(replay.get("goalMet")).isEqualTo(true);
        assertThat(replay.get("streakDays")).isEqualTo(3);
        assertThat(replay.get("weeklyGoalDays")).isEqualTo(3);
        assertThat(replay.get("completedStudyDays")).isEqualTo(3);
        assertThat(replay.get("weeklyGoalMet")).isEqualTo(true);
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM learner_commitment_sessions WHERE user_id=? AND session_id=?
                """, Integer.class, learner.id(), sessionId)).isEqualTo(1);
        assertThat(jdbc.queryForObject("""
                SELECT sessions_completed FROM learner_daily_commitments
                WHERE user_id=? AND local_date=?
                """, Integer.class, learner.id(), today)).isEqualTo(1);
    }

    @Test
    void incompleteDayDoesNotEraseYesterdayStreakBeforeLocalDayEnds() {
        CurrentUser learner = createLearner("grace");
        savePreferences(learner.id(), 20, 4);
        LocalDate today = LocalDate.parse("2026-12-02");
        jdbc.update("""
                INSERT INTO learner_daily_commitments(
                    id,user_id,local_date,timezone,goal_minutes,completed_minutes,sessions_completed)
                VALUES (?,?,?,'UTC',20,20,1),(?,?,?,'UTC',20,20,1)
                """, UUID.randomUUID(), learner.id(), today.minusDays(1),
                UUID.randomUUID(), learner.id(), today.minusDays(2));
        var controller = new LearnerCommitmentController(jdbc,
                Clock.fixed(Instant.parse("2026-12-02T12:00:00Z"), ZoneOffset.UTC));

        Map<String, Object> result = controller.show(learner, "UTC", null);

        assertThat(result.get("completedMinutes")).isEqualTo(0);
        assertThat(result.get("goalMet")).isEqualTo(false);
        assertThat(result.get("streakDays")).isEqualTo(2);
    }

    @Test
    void commitmentHistoryIsIsolatedToTheAuthenticatedLearner() {
        CurrentUser owner = createLearner("commitment-owner");
        CurrentUser other = createLearner("commitment-other");
        LocalDate today = LocalDate.parse("2026-12-02");
        jdbc.update("""
                INSERT INTO learner_daily_commitments(
                    id,user_id,local_date,timezone,goal_minutes,completed_minutes,sessions_completed)
                VALUES (?, ?, ?,'UTC',30,30,1)
                """, UUID.randomUUID(), owner.id(), today);
        var controller = new LearnerCommitmentController(jdbc,
                Clock.fixed(Instant.parse("2026-12-02T12:00:00Z"), ZoneOffset.UTC));

        Map<String, Object> result = controller.show(other, "UTC", null);

        assertThat(result.get("completedMinutes")).isEqualTo(0);
        assertThat(result.get("streakDays")).isEqualTo(0);
        assertThat(result.get("completedStudyDays")).isEqualTo(0);
        assertThat(result.get("weeklyGoalMet")).isEqualTo(false);
    }

    @Test
    void invalidTimezoneIsRejectedAsAValidationError() {
        CurrentUser learner = createLearner("commitment-invalid-zone");
        var controller = new LearnerCommitmentController(jdbc, Clock.systemUTC());

        assertThatThrownBy(() -> controller.show(learner, "Not/A_Real_Zone", null))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class)
                .satisfies(error -> assertThat(
                        ((org.springframework.web.server.ResponseStatusException) error).getStatusCode().value())
                        .isEqualTo(422));
    }

    private static CurrentUser createLearner(String prefix) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO users(id,name,email,password_hash,status)
                VALUES (?,?,?,'test-hash','ACTIVE')
                """, id, prefix, prefix + "-" + id + "@example.test");
        return new CurrentUser(id, prefix, prefix + "-" + id + "@example.test",
                List.of("LEARNER"), List.of(), List.of(JIA_ID));
    }

    private static void savePreferences(UUID userId, int dailyGoal, int weeklyGoal) {
        jdbc.update("""
                INSERT INTO learner_reminder_preferences(
                    user_id,enabled,timezone,reminder_time,daily_goal_minutes,weekly_goal_days)
                VALUES (?,false,'UTC','19:00',?,?)
                """, userId, dailyGoal, weeklyGoal);
    }
}
