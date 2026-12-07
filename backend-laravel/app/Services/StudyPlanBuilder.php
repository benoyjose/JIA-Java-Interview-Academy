<?php

namespace App\Services;

use DateTimeImmutable;

final class StudyPlanBuilder
{
    /**
     * Build a deterministic, explainable plan from server-owned learner evidence.
     *
     * @param array<int, array<string, mixed>> $lessons
     * @param array<int, array<string, mixed>> $topics
     * @param array<int, array<string, mixed>> $prerequisites
     * @param array<int, array<string, mixed>> $reviews
     * @param array<int, array<string, mixed>> $starterLessons
     * @return array<int, array<string, mixed>>
     */
    public function build(
        array $lessons,
        array $topics,
        int $dailyMinutes = 30,
        array $prerequisites = [],
        array $reviews = [],
        array $starterLessons = [],
    ): array {
        $minutes = max(10, min(180, $dailyMinutes));
        $tasks = [];

        foreach ($prerequisites as $prerequisite) {
            $tasks[] = [
                'kind' => 'UNLOCK_PREREQUISITE',
                'lessonSlug' => (string) $prerequisite['lessonSlug'],
                'topicSlug' => (string) $prerequisite['topicSlug'],
                'title' => 'Complete prerequisite: '.$prerequisite['title'],
                'minutes' => 15,
                'reason' => 'Required before one or more published lessons can be started',
                'priority' => 120,
                'reasonCode' => 'PREREQUISITE_REQUIRED',
                'unlocksLessonSlugs' => array_values($prerequisite['unlocksLessonSlugs'] ?? []),
            ];
        }

        foreach ($reviews as $review) {
            $tasks[] = [
                'kind' => 'SPACED_REVIEW',
                'lessonSlug' => (string) $review['lessonSlug'],
                'topicSlug' => (string) $review['topicSlug'],
                'title' => 'Review '.$review['title'],
                'minutes' => 10,
                'reason' => 'Scheduled review is due',
                'priority' => 110,
                'dueAt' => $review['dueAt'],
                'reasonCode' => 'REVIEW_DUE',
                'unlocksLessonSlugs' => [],
            ];
        }

        foreach ($topics as $topic) {
            $accuracy = $this->accuracyPercent($topic['accuracyPercent'] ?? null);
            if ($accuracy !== null && $accuracy >= 80) {
                continue;
            }
            $tasks[] = [
                'kind' => 'PRACTICE_TOPIC',
                'topicSlug' => (string) $topic['topicSlug'],
                'title' => 'Practice '.$topic['topicName'],
                'minutes' => 10,
                'reason' => $accuracy === null ? 'Build a baseline' : 'Accuracy is '.round($accuracy).'%; reinforce this topic',
                'priority' => $accuracy === null ? 40 : max(1, 100 - $accuracy),
                'reasonCode' => 'WEAK_TOPIC',
                'unlocksLessonSlugs' => [],
            ];
        }

        foreach ($lessons as $lesson) {
            $progress = (float) ($lesson['progressPercent'] ?? 0);
            if ($progress >= 100) {
                continue;
            }
            $tasks[] = [
                'kind' => 'CONTINUE_LESSON',
                'lessonSlug' => (string) $lesson['lessonSlug'],
                'title' => 'Continue '.$lesson['title'],
                'minutes' => 15,
                'reason' => $progress > 0 ? 'Resume from '.round($progress).'% complete' : 'Start a recommended lesson',
                'priority' => 25 + (int) round($progress / 4),
                'reasonCode' => 'CONTINUE_LESSON',
                'unlocksLessonSlugs' => [],
            ];
        }

        if ($tasks === []) {
            foreach ($starterLessons as $lesson) {
                $tasks[] = [
                    'kind' => 'START_LESSON',
                    'lessonSlug' => (string) $lesson['lessonSlug'],
                    'topicSlug' => (string) $lesson['topicSlug'],
                    'title' => 'Start '.$lesson['title'],
                    'minutes' => 15,
                    'reason' => 'Recommended starting point for a new learner',
                    'priority' => 50,
                    'reasonCode' => 'NEW_LEARNER_START',
                    'unlocksLessonSlugs' => [],
                ];
            }
        }

        usort($tasks, static function (array $a, array $b): int {
            foreach ([
                ['priority', -1],
                ['dueAt', 1],
                ['kind', 1],
                ['topicSlug', 1],
                ['lessonSlug', 1],
                ['title', 1],
            ] as [$key, $direction]) {
                $left = $a[$key] ?? '';
                $right = $b[$key] ?? '';
                if ($key === 'dueAt') {
                    $leftDue = isset($a['dueAt']) ? new DateTimeImmutable((string) $a['dueAt']) : null;
                    $rightDue = isset($b['dueAt']) ? new DateTimeImmutable((string) $b['dueAt']) : null;
                    $comparison = $leftDue === null
                        ? ($rightDue === null ? 0 : 1)
                        : ($rightDue === null ? -1 : ($leftDue <=> $rightDue));
                } else {
                    $comparison = is_numeric($left) && is_numeric($right)
                        ? ((float) $left <=> (float) $right)
                        : strcmp((string) $left, (string) $right);
                }
                if ($comparison !== 0) {
                    return $comparison * $direction;
                }
            }

            return 0;
        });

        $budget = $minutes;
        $plan = [];
        foreach ($tasks as $task) {
            if ($budget <= 0) {
                break;
            }
            $task['minutes'] = min(max(1, (int) $task['minutes']), $budget);
            unset($task['priority']);
            $plan[] = $task;
            $budget -= $task['minutes'];
        }

        return $plan;
    }

    private function accuracyPercent(mixed $value): ?float
    {
        if (!is_numeric($value)) {
            return null;
        }
        $accuracy = (float) $value;
        if (!is_finite($accuracy) || $accuracy < 0 || $accuracy > 100) {
            return null;
        }
        return $accuracy;
    }
}