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
        self::assertSame('WEAK_TOPIC', $plan[0]['reasonCode']);
        self::assertSame(20, array_sum(array_column($plan, 'minutes')));
        self::assertCount(2, $plan);
        self::assertSame('CONTINUE_LESSON', $plan[1]['reasonCode']);
        self::assertSame([], $plan[1]['unlocksLessonSlugs']);
    }

    public function test_prerequisites_and_due_reviews_precede_weak_topics_with_actionable_metadata(): void
    {
        $plan = (new StudyPlanBuilder())->build(
            [],
            [['topicSlug' => 'concurrency', 'topicName' => 'Concurrency', 'accuracyPercent' => 35]],
            40,
            [[
                'lessonSlug' => 'java-basics',
                'title' => 'Java Basics',
                'topicSlug' => 'java',
                'unlocksLessonSlugs' => ['streams', 'collections'],
            ]],
            [[
                'lessonSlug' => 'streams',
                'title' => 'Streams',
                'topicSlug' => 'java',
                'dueAt' => '2026-12-01T12:00:00Z',
            ]],
        );

        self::assertSame(['PREREQUISITE_REQUIRED', 'REVIEW_DUE', 'WEAK_TOPIC'],
            array_column($plan, 'reasonCode'));
        self::assertSame(['streams', 'collections'], $plan[0]['unlocksLessonSlugs']);
        self::assertSame('2026-12-01T12:00:00Z', $plan[1]['dueAt']);
    }

    public function test_new_learner_gets_deterministic_starter_content_when_no_evidence_exists(): void
    {
        $builder = new StudyPlanBuilder();
        $starter = [
            ['lessonSlug' => 'java-basics', 'title' => 'Java Basics', 'topicSlug' => 'java'],
            ['lessonSlug' => 'oop', 'title' => 'Object Orientation', 'topicSlug' => 'java'],
        ];

        $first = $builder->build([], [], 30, [], [], $starter);
        $second = $builder->build([], [], 30, [], [], $starter);

        self::assertSame($first, $second);
        self::assertSame(['NEW_LEARNER_START', 'NEW_LEARNER_START'], array_column($first, 'reasonCode'));
        self::assertSame(['java-basics', 'oop'], array_column($first, 'lessonSlug'));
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
}
