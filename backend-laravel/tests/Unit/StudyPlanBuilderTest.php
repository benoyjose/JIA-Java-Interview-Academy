<?php

namespace Tests\Unit;

use App\Services\StudyPlanBuilder;
use PHPUnit\Framework\TestCase;

final class StudyPlanBuilderTest extends TestCase
{
    public function test_plan_prioritizes_weak_topics_and_respects_time_budget(): void
    {
        $plan = (new StudyPlanBuilder())->build(
            [['lessonSlug' => 'streams', 'title' => 'Streams', 'progressPercent' => 20]],
            [['topicSlug' => 'concurrency', 'topicName' => 'Concurrency', 'accuracyPercent' => 35],
             ['topicSlug' => 'collections', 'topicName' => 'Collections', 'accuracyPercent' => 95]],
            20,
        );
        self::assertSame('concurrency', $plan[0]['topicSlug']);
        self::assertSame(20, array_sum(array_column($plan, 'minutes')));
        self::assertCount(2, $plan);
    }

    public function test_plan_clamps_daily_minutes_and_skips_completed_or_mastered_items(): void
    {
        $plan = (new StudyPlanBuilder())->build(
            [['lessonSlug' => 'done', 'title' => 'Done', 'progressPercent' => 100]],
            [['topicSlug' => 'mastered', 'topicName' => 'Mastered', 'accuracyPercent' => 100]],
            1,
        );
        self::assertSame([], $plan);
    }

    public function test_invalid_accuracy_is_treated_as_unmeasured_evidence(): void
    {
        foreach ([-1, 101, 'not-a-number', NAN] as $accuracy) {
            $plan = (new StudyPlanBuilder())->build([], [[
                'topicSlug' => 'java-concurrency',
                'topicName' => 'Java concurrency',
                'accuracyPercent' => $accuracy,
            ]], 10);

            self::assertSame('Build a baseline', $plan[0]['reason']);
            self::assertSame(10, $plan[0]['minutes']);
        }
    }

    public function test_equal_priority_reviews_are_ordered_by_earliest_due_instant(): void
    {
        $plan = (new StudyPlanBuilder())->build([], [], 30, [], [
            ['lessonSlug' => 'z-review', 'topicSlug' => 'java', 'title' => 'Review',
                'dueAt' => '2026-12-10T09:00:00Z'],
            ['lessonSlug' => 'a-review', 'topicSlug' => 'java', 'title' => 'Review',
                'dueAt' => '2026-12-08T09:00:00Z'],
        ]);

        self::assertSame(['a-review', 'z-review'], array_column($plan, 'lessonSlug'));
    }
}
