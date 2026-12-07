package com.jia.academy.learning.service;

import static org.assertj.core.api.Assertions.assertThat;
import java.util.List;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class StudyPlanServiceTest {
    private final StudyPlanService service = new StudyPlanService();

    @Test void weakTopicsRankAheadOfLessonsAndMasteredTopicsAreExcludedByPolicy() {
        assertThat(StudyPlanService.topicPriority(28)).isGreaterThan(StudyPlanService.topicPriority(76));
        assertThat(StudyPlanService.topicPriority(100)).isEqualTo(1);
        assertThat(StudyPlanService.topicPriority(null)).isEqualTo(40);
    }

    @Test void planNeverExceedsRequestedBudgetAndTruncatesFinalTask() {
        var tasks = List.of(new StudyPlanService.Task("TOPIC","Concurrency",null,"concurrency",10,"weak",72),
            new StudyPlanService.Task("LESSON","Streams","streams",null,15,"resume",30));
        var plan = service.allocate(tasks, 20);
        assertThat(plan).hasSize(2);
        assertThat(plan.stream().mapToInt(StudyPlanService.Task::minutes).sum()).isEqualTo(20);
        assertThat(plan.getLast().minutes()).isEqualTo(10);
    }

    @Test void fiveMinuteDailyGoalIsHonoredWithoutOverallocating() {
        var task = new StudyPlanService.Task("START_LESSON", "Start", "start", null, 15, "new", 50);
        assertThat(service.allocate(List.of(task), 5)).singleElement()
                .extracting(StudyPlanService.Task::minutes).isEqualTo(5);
    }

    @Test void equalPriorityTasksHaveStableLexicalOrderRegardlessOfInputOrder() {
        var later = new StudyPlanService.Task("PRACTICE_TOPIC","Zulu",null,"zulu",10,"practice",45);
        var earlier = new StudyPlanService.Task("PRACTICE_TOPIC","Alpha",null,"alpha",10,"practice",45);
        assertThat(service.allocate(List.of(later, earlier), 30))
                .extracting(StudyPlanService.Task::topicSlug).containsExactly("alpha", "zulu");
        assertThat(service.allocate(List.of(earlier, later), 30))
                .extracting(StudyPlanService.Task::topicSlug).containsExactly("alpha", "zulu");
    }

    @Test void invalidTaskDurationStillConsumesAtLeastOneMinuteAndPlanRemainsBounded() {
        var plan = service.allocate(List.of(new StudyPlanService.Task("TASK","Zero",null,null,0,"edge",10)), 10);
        assertThat(plan).hasSize(1);
        assertThat(plan.getFirst().minutes()).isEqualTo(1);
    }
    @Test void unmetPrerequisitesRankAheadOfReviewsAndRoutinePractice() {
        var practice = new StudyPlanService.Task("PRACTICE_TOPIC", "Weak topic", null, "weak", 10, "weak", 100);
        var review = new StudyPlanService.Task("SPACED_REVIEW", "Review", "review", null, 10, "due", 110);
        var prerequisite = new StudyPlanService.Task("UNLOCK_PREREQUISITE", "Complete prerequisite", "basics", "java", 15, "required", 120);
        assertThat(service.allocate(List.of(practice, review, prerequisite), 35))
                .extracting(StudyPlanService.Task::kind)
                .containsExactly("UNLOCK_PREREQUISITE", "SPACED_REVIEW", "PRACTICE_TOPIC");
    }

    @Test void taskReasonCodesAndUnlockTargetsSurviveDailyBudgetAllocation() {
        var prerequisite = new StudyPlanService.Task("UNLOCK_PREREQUISITE", "Complete Java basics",
                "java-basics", "java", 15, "Required before streams", 120, null,
                "PREREQUISITE_REQUIRED", List.of("streams", "collections"));
        var plan = service.allocate(List.of(prerequisite), 10);

        assertThat(plan).singleElement().satisfies(task -> {
            assertThat(task.reasonCode()).isEqualTo("PREREQUISITE_REQUIRED");
            assertThat(task.unlocksLessonSlugs()).containsExactly("streams", "collections");
            assertThat(task.minutes()).isEqualTo(10);
        });
    }

    @Test void dueReviewsRankAheadOfWeakTopicPractice() {
        var weak = new StudyPlanService.Task("PRACTICE_TOPIC", "Weak topic", null, "weak", 10, "accuracy is 0%", 100);
        Instant dueAt = Instant.parse("2026-11-30T12:00:00Z");
        var due = new StudyPlanService.Task("SPACED_REVIEW", "Review lesson", "lesson", null, 10, "review is due", 110, dueAt);
        assertThat(service.allocate(List.of(weak, due), 30))
                .extracting(StudyPlanService.Task::kind)
                 .containsExactly("SPACED_REVIEW", "PRACTICE_TOPIC");
        assertThat(service.allocate(List.of(due), 10).getFirst().dueAt()).isEqualTo(dueAt);
    }

    @Test void equallyPrioritizedReviewsAreOrderedByEarliestDueInstant() {
        var later = new StudyPlanService.Task("SPACED_REVIEW", "Review", "z-review", null, 10,
                "due later", 110, Instant.parse("2026-12-10T09:00:00Z"));
        var earlier = new StudyPlanService.Task("SPACED_REVIEW", "Review", "a-review", null, 10,
                "due first", 110, Instant.parse("2026-12-08T09:00:00Z"));
        assertThat(service.allocate(List.of(later, earlier), 30))
                .extracting(StudyPlanService.Task::lessonSlug)
                .containsExactly("a-review", "z-review");
    }

}
