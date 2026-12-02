package com.jia.academy.learning.service;

import java.util.List;

/** Recommends sustainable goal adjustments without silently changing learner settings. */
public class LearnerGoalProgression {
    public Recommendation recommend(int currentGoalMinutes, List<Day> days) {
        if (currentGoalMinutes < 5 || currentGoalMinutes > 240) {
            throw new IllegalArgumentException("Goal must be between 5 and 240 minutes");
        }
        List<Day> sample = days == null ? List.of() : days.stream().limit(7).toList();
        int qualifyingDays = 0;
        for (Day day : sample) {
            if (day.goalMinutes() < 5 || day.goalMinutes() > 240 || day.completedMinutes() < 0) {
                throw new IllegalArgumentException("Daily commitment data is invalid");
            }
            if (day.completedMinutes() >= day.goalMinutes()) qualifyingDays++;
        }
        if (sample.size() < 3) {
            return new Recommendation(currentGoalMinutes, qualifyingDays, sample.size(), "INSUFFICIENT_HISTORY");
        }
        if (qualifyingDays >= 5) {
            return new Recommendation(Math.min(240, currentGoalMinutes + 5), qualifyingDays, sample.size(),
                    currentGoalMinutes == 240 ? "GOAL_AT_LIMIT" : "CONSISTENT_PROGRESS");
        }
        if (qualifyingDays <= 2) {
            return new Recommendation(Math.max(5, currentGoalMinutes - 5), qualifyingDays, sample.size(),
                    currentGoalMinutes == 5 ? "GOAL_AT_LIMIT" : "REDUCE_FRICTION");
        }
        return new Recommendation(currentGoalMinutes, qualifyingDays, sample.size(), "MAINTAIN_GOAL");
    }

    public record Day(int goalMinutes, int completedMinutes) {}
    public record Recommendation(int recommendedGoalMinutes, int qualifyingDays, int sampleDays, String reason) {}
}
