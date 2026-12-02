package com.jia.academy.learning.api;

import com.jia.academy.learning.service.LearnerGoalProgression;
import com.jia.academy.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Learner-local daily commitments, weekly targets and non-punitive streak reporting. */
@RestController
@RequestMapping("/api/v1/me/commitment")
public class LearnerCommitmentController {
    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final LearnerGoalProgression progression = new LearnerGoalProgression();

    @Autowired
    public LearnerCommitmentController(JdbcTemplate jdbc) {
        this(jdbc, Clock.systemUTC());
    }

    LearnerCommitmentController(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @GetMapping
    public Map<String, Object> show(@AuthenticationPrincipal CurrentUser user,
            @RequestParam String timezone,
            @RequestParam(required = false) Integer goalMinutes) {
        requireLearner(user);
        ZoneId zone = zone(timezone);
        if (goalMinutes != null && (goalMinutes < 5 || goalMinutes > 240)) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "goalMinutes must be between 5 and 240");
        }

        LocalDate today = LocalDate.now(clock.withZone(zone));
        GoalSettings settings = goalSettings(user.id());
        DailyCommitment current = jdbc.query("""
                SELECT goal_minutes,completed_minutes FROM learner_daily_commitments
                WHERE user_id=? AND local_date=?
                """, (rs, row) -> new DailyCommitment(rs.getInt("goal_minutes"),
                rs.getInt("completed_minutes")), user.id(), today)
                .stream().findFirst().orElse(null);
        int dailyGoal = current != null ? current.goalMinutes()
                : goalMinutes != null ? goalMinutes : effectiveGoal(settings.dailyGoalMinutes());
        int completedMinutes = current == null ? 0 : current.completedMinutes();

        List<LocalDate> qualifyingDates = jdbc.query("""
                SELECT local_date FROM learner_daily_commitments
                WHERE user_id=? AND completed_minutes>=goal_minutes
                ORDER BY local_date DESC LIMIT 400
                """, (rs, row) -> rs.getObject("local_date", LocalDate.class), user.id());
        int streakDays = streak(qualifyingDates, today);

        LocalDate weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        Integer completedStudyDays = jdbc.queryForObject("""
                SELECT COUNT(*) FROM learner_daily_commitments
                WHERE user_id=? AND local_date>=? AND local_date<=?
                  AND completed_minutes>=goal_minutes
                """, Integer.class, user.id(), weekStart, today);
        List<LearnerGoalProgression.Day> history = jdbc.query("""
                SELECT goal_minutes,completed_minutes FROM learner_daily_commitments
                WHERE user_id=? AND local_date>=? AND local_date<=?
                ORDER BY local_date DESC LIMIT 7
                """, (rs, row) -> new LearnerGoalProgression.Day(
                rs.getInt("goal_minutes"), rs.getInt("completed_minutes")),
                user.id(), today.minusDays(6), today);
        LearnerGoalProgression.Recommendation recommendation =
                progression.recommend(dailyGoal, history);

        return Map.ofEntries(
                Map.entry("date", today),
                Map.entry("timezone", zone.getId()),
                Map.entry("goalMinutes", dailyGoal),
                Map.entry("completedMinutes", completedMinutes),
                Map.entry("goalMet", completedMinutes >= dailyGoal),
                Map.entry("streakDays", streakDays),
                Map.entry("weeklyGoalDays", settings.weeklyGoalDays()),
                Map.entry("completedStudyDays", completedStudyDays == null ? 0 : completedStudyDays),
                Map.entry("weeklyGoalMet", (completedStudyDays == null ? 0 : completedStudyDays)
                        >= settings.weeklyGoalDays()),
                Map.entry("goalRecommendation", recommendation));
    }

    @PostMapping("/sessions")
    @Transactional
    public Map<String, Object> record(@AuthenticationPrincipal CurrentUser user,
            @Valid @RequestBody RecordSessionRequest request) {
        requireLearner(user);
        ZoneId zone = zone(request.timezone());
        LocalDate today = LocalDate.now(clock.withZone(zone));
        GoalSettings settings = goalSettings(user.id());
        int goal = request.goalMinutes() == null
                ? effectiveGoal(settings.dailyGoalMinutes()) : request.goalMinutes();

        int inserted = jdbc.update("""
                INSERT INTO learner_commitment_sessions(session_id,user_id,local_date,minutes)
                VALUES (?,?,?,?)
                ON CONFLICT (session_id) DO NOTHING
                """, request.sessionId(), user.id(), today, request.minutes());
        if (inserted > 0) {
            jdbc.update("""
                    INSERT INTO learner_daily_commitments(
                        id,user_id,local_date,timezone,goal_minutes,completed_minutes,sessions_completed)
                    VALUES (?,?,?,?,?,0,0)
                    ON CONFLICT (user_id,local_date) DO UPDATE
                    SET timezone=EXCLUDED.timezone,goal_minutes=EXCLUDED.goal_minutes,updated_at=now()
                    """, UUID.randomUUID(), user.id(), today, zone.getId(), goal);
            jdbc.update("""
                    UPDATE learner_daily_commitments
                    SET completed_minutes=LEAST(1440,completed_minutes+?),
                        sessions_completed=sessions_completed+1,updated_at=now()
                    WHERE user_id=? AND local_date=?
                    """, request.minutes(), user.id(), today);
        }
        return show(user, zone.getId(), null);
    }

    private GoalSettings goalSettings(UUID userId) {
        return jdbc.query("""
                SELECT daily_goal_minutes,weekly_goal_days
                FROM learner_reminder_preferences WHERE user_id=?
                """, (rs, row) -> new GoalSettings(
                rs.getInt("daily_goal_minutes"), rs.getInt("weekly_goal_days")), userId)
                .stream().findFirst().orElse(new GoalSettings(30, 5));
    }

    private static int effectiveGoal(int savedGoal) {
        // A zero daily goal disables the plan budget cap; commitment tracking
        // remains available with the conservative 30-minute default.
        return savedGoal == 0 ? 30 : Math.max(5, Math.min(240, savedGoal));
    }

    private static int streak(List<LocalDate> qualifyingDates, LocalDate today) {
        var dates = new java.util.HashSet<>(qualifyingDates);
        LocalDate cursor = dates.contains(today) ? today : today.minusDays(1);
        int count = 0;
        while (dates.contains(cursor)) {
            count++;
            cursor = cursor.minusDays(1);
        }
        return count;
    }

    private static ZoneId zone(String timezone) {
        try {
            return ZoneId.of(timezone);
        } catch (DateTimeException error) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "timezone must be a valid IANA timezone", error);
        }
    }

    private static void requireLearner(CurrentUser user) {
        if (user == null || user.id() == null || user.roles() == null || !user.roles().contains("LEARNER")) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in as a learner");
        }
    }

    public record RecordSessionRequest(
            @NotNull String timezone,
            @Min(1) @Max(240) int minutes,
            @NotNull UUID sessionId,
            @Min(5) @Max(240) Integer goalMinutes) {}

    private record GoalSettings(int dailyGoalMinutes, int weeklyGoalDays) {}
    private record DailyCommitment(int goalMinutes, int completedMinutes) {}
}
