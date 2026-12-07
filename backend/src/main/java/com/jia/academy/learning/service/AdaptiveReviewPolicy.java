package com.jia.academy.learning.service;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

public final class AdaptiveReviewPolicy {
    private AdaptiveReviewPolicy() {}
    public record Evidence(String questionId, Instant lastAttemptAt, int recentWrong,
                           int correctStreak, int confidencePercent) {
        public Evidence {
            if (questionId == null || questionId.isBlank()) throw new IllegalArgumentException("questionId is required");
            if (recentWrong < 0 || correctStreak < 0) throw new IllegalArgumentException("counts cannot be negative");
            if (confidencePercent < 0 || confidencePercent > 100) {
                throw new IllegalArgumentException("confidencePercent must be between 0 and 100");
            }
        }
    }
    public record Candidate(String questionId, Instant dueAt, int priority, String reason) {}
    public static int intervalDays(Evidence e) {
        Objects.requireNonNull(e);
        if (e.recentWrong() > 0 || e.confidencePercent() < 50 || e.correctStreak() == 0) return 1;
        if (e.confidencePercent() < 75 || e.correctStreak() == 1) return 2;
        return Math.min(30, 4 * (1 + Math.min(6, e.correctStreak() - 2)));
    }
    public static List<Candidate> due(List<Evidence> evidence, Instant now, int limit) {
        Objects.requireNonNull(evidence); Objects.requireNonNull(now);
        if (limit < 1 || limit > 100) throw new IllegalArgumentException("limit must be 1..100");
        return evidence.stream().filter(e -> e.lastAttemptAt() != null)
            .map(e -> new Candidate(e.questionId(), e.lastAttemptAt().plus(Duration.ofDays(intervalDays(e))),
                Math.min(100, 50 + e.recentWrong() * 10 + (100 - e.confidencePercent()) / 2),
                e.recentWrong() > 0 ? "RECENT_ERROR" : "SPACED_RECALL"))
            .filter(c -> !c.dueAt().isAfter(now))
            .sorted(Comparator.comparingInt(Candidate::priority).reversed().thenComparing(Candidate::dueAt).thenComparing(Candidate::questionId))
            .limit(limit).toList();
    }
}