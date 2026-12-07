package com.jia.academy.learning.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.time.Instant;
import org.springframework.stereotype.Service;

@Service
public class StudyPlanService {
    public record Task(String kind, String title, String lessonSlug, String topicSlug,
                      int minutes, String reason, int priority, Instant dueAt,
                      String reasonCode, List<String> unlocksLessonSlugs) {
        public Task(String kind, String title, String lessonSlug, String topicSlug,
                    int minutes, String reason, int priority) {
            this(kind, title, lessonSlug, topicSlug, minutes, reason, priority, null);
        }

        public Task(String kind, String title, String lessonSlug, String topicSlug,
                    int minutes, String reason, int priority, Instant dueAt) {
            this(kind, title, lessonSlug, topicSlug, minutes, reason, priority, dueAt,
                    reasonCodeFor(kind), List.of());
        }

        public Task {
            reasonCode = reasonCode == null || reasonCode.isBlank() ? reasonCodeFor(kind) : reasonCode;
            unlocksLessonSlugs = unlocksLessonSlugs == null ? List.of() : List.copyOf(unlocksLessonSlugs);
        }

        private static String reasonCodeFor(String kind) {
            return switch (kind) {
                case "UNLOCK_PREREQUISITE" -> "PREREQUISITE_REQUIRED";
                case "SPACED_REVIEW" -> "REVIEW_DUE";
                case "CONTINUE_LESSON" -> "CONTINUE_LESSON";
                case "PRACTICE_TOPIC" -> "WEAK_TOPIC";
                case "START_LESSON" -> "NEW_LEARNER_START";
                default -> "RECOMMENDED";
            };
        }
    }

    private static final Comparator<Task> PLAN_ORDER =
            Comparator.comparingInt(Task::priority).reversed()
                    // Among equally prioritized tasks, never let an older review hide behind a newer one.
                    .thenComparing(Task::dueAt, Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparing(Task::kind, Comparator.nullsLast(String::compareTo))
                    .thenComparing(Task::topicSlug, Comparator.nullsLast(String::compareTo))
                    .thenComparing(Task::lessonSlug, Comparator.nullsLast(String::compareTo))
                    .thenComparing(Task::title, Comparator.nullsLast(String::compareTo));

    /** Allocate a bounded daily plan with a stable order for equal-priority candidates. */
    public List<Task> allocate(List<Task> candidates, int dailyMinutes) {
        int budget = Math.max(5, Math.min(180, dailyMinutes));
        List<Task> sorted = new ArrayList<>(candidates);
        sorted.sort(PLAN_ORDER);
        List<Task> plan = new ArrayList<>();
        for (Task task : sorted) {
            if (budget <= 0) break;
            int allotted = Math.min(Math.max(1, task.minutes()), budget);
            plan.add(new Task(task.kind(), task.title(), task.lessonSlug(), task.topicSlug(),
                    allotted, task.reason(), task.priority(), task.dueAt(), task.reasonCode(),
                    task.unlocksLessonSlugs()));
            budget -= allotted;
        }
        return List.copyOf(plan);
    }

    public static int topicPriority(Integer accuracyPercent) {
        return accuracyPercent == null ? 40 : Math.max(1, 100 - Math.max(0, Math.min(100, accuracyPercent)));
    }
}
