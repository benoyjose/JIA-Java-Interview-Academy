<?php
namespace App\Services;

use InvalidArgumentException;

final class LearnerMasteryProfile
{
    public function evaluate(
        int $correct,
        int $answered,
        int $completed,
        int $available,
        ?\DateTimeImmutable $last,
        \DateTimeImmutable $now,
        int $confidencePercent = 50
    ): array {
        if ($answered < 0 || $correct < 0 || $correct > $answered
            || $completed < 0 || $available < 0 || $completed > $available) {
            throw new InvalidArgumentException('Invalid mastery evidence');
        }
        if ($confidencePercent < 0 || $confidencePercent > 100) {
            throw new InvalidArgumentException('Confidence must be between 0 and 100');
        }
        if ($answered === 0) {
            return ['score' => 0, 'band' => 'NOT_ASSESSED', 'reviewDue' => false, 'modelVersion' => 1];
        }

        // Keep Laravel aligned with the canonical Spring Boot model v1:
        // 75% objective assessment, 15% lesson completion, 10% learner confidence.
        $quizScore = 100 * $correct / $answered;
        $completionScore = $available === 0 ? 0 : 100 * $completed / $available;
        $score = (int) round($quizScore * 0.75 + $completionScore * 0.15 + $confidencePercent * 0.10);
        $due = $last === null || $last <= $now->modify('-30 days');
        $band = $due && $score >= 70 ? 'REVIEW_DUE'
            : ($score >= 85 ? 'MASTERED' : ($score >= 60 ? 'PRACTICING' : 'DEVELOPING'));

        return ['score' => $score, 'band' => $band, 'reviewDue' => $due, 'modelVersion' => 1];
    }
}
