package com.jia.academy.learning.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.Test;

class LearnerGoalProgressionTest {
    private final LearnerGoalProgression policy = new LearnerGoalProgression();

    @Test
    void consistentWeekRecommendsFiveMoreMinutesWithoutMutatingTheGoal() {
        var days = java.util.stream.IntStream.range(0, 7)
                .mapToObj(ignored -> new LearnerGoalProgression.Day(30, 35)).toList();
        var result = policy.recommend(30, days);
        assertThat(result.recommendedGoalMinutes()).isEqualTo(35);
        assertThat(result.qualifyingDays()).isEqualTo(7);
        assertThat(result.reason()).isEqualTo("CONSISTENT_PROGRESS");
    }

    @Test
    void lowCompletionReducesGoalButNeverBelowFiveMinutes() {
        var days = java.util.stream.IntStream.range(0, 7)
                .mapToObj(ignored -> new LearnerGoalProgression.Day(10, 0)).toList();
        assertThat(policy.recommend(7, days).recommendedGoalMinutes()).isEqualTo(5);
        assertThat(policy.recommend(5, days).reason()).isEqualTo("GOAL_AT_LIMIT");
    }

    @Test
    void insufficientHistoryAndMixedWeeksDoNotChangeTheGoal() {
        assertThat(policy.recommend(45, List.of(
                new LearnerGoalProgression.Day(45, 45),
                new LearnerGoalProgression.Day(45, 45))).reason()).isEqualTo("INSUFFICIENT_HISTORY");
        var mixed = List.of(
                new LearnerGoalProgression.Day(30, 30),
                new LearnerGoalProgression.Day(30, 30),
                new LearnerGoalProgression.Day(30, 30),
                new LearnerGoalProgression.Day(30, 0));
        assertThat(policy.recommend(30, mixed).recommendedGoalMinutes()).isEqualTo(30);
        assertThat(policy.recommend(240, java.util.Collections.nCopies(7,
                new LearnerGoalProgression.Day(240, 240))).recommendedGoalMinutes()).isEqualTo(240);
    }

    @Test
    void rejectsInvalidGoalsAndDailyEvidence() {
        assertThrows(IllegalArgumentException.class, () -> policy.recommend(0, List.of()));
        assertThrows(IllegalArgumentException.class, () -> policy.recommend(30,
                List.of(new LearnerGoalProgression.Day(4, 30))));
        assertThrows(IllegalArgumentException.class, () -> policy.recommend(30,
                List.of(new LearnerGoalProgression.Day(30, -1))));
    }
}
