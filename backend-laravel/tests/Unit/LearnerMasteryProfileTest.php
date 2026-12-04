<?php
namespace Tests\Unit;

use App\Services\LearnerMasteryProfile;
use DateTimeImmutable;
use InvalidArgumentException;
use PHPUnit\Framework\TestCase;

final class LearnerMasteryProfileTest extends TestCase
{
    public function test_no_assessment_is_not_mastery(): void
    {
        $r = (new LearnerMasteryProfile())->evaluate(0, 0, 0, 4, null, new DateTimeImmutable('2026-11-24'));
        self::assertSame('NOT_ASSESSED', $r['band']);
        self::assertSame(0, $r['score']);
    }

    public function test_stale_high_performance_evidence_requires_review(): void
    {
        $r = (new LearnerMasteryProfile())->evaluate(
            9, 10, 8, 10, new DateTimeImmutable('2026-10-01'), new DateTimeImmutable('2026-11-24'), 50
        );
        self::assertSame(85, $r['score']);
        self::assertSame('REVIEW_DUE', $r['band']);
    }

    public function test_confidence_contributes_using_the_shared_model_weights(): void
    {
        $r = (new LearnerMasteryProfile())->evaluate(
            19, 20, 8, 10, new DateTimeImmutable('2026-11-20'), new DateTimeImmutable('2026-11-24'), 90
        );
        self::assertSame(92, $r['score']);
        self::assertSame('MASTERED', $r['band']);
        self::assertFalse($r['reviewDue']);
    }

    public function test_future_dated_evidence_is_not_marked_stale(): void
    {
        $r = (new LearnerMasteryProfile())->evaluate(
            19, 20, 8, 10, new DateTimeImmutable('2026-11-25'), new DateTimeImmutable('2026-11-24'), 90
        );
        self::assertFalse($r['reviewDue']);
        self::assertSame('MASTERED', $r['band']);
    }

    public function test_confidence_outside_supported_range_is_rejected(): void
    {
        $this->expectException(InvalidArgumentException::class);
        (new LearnerMasteryProfile())->evaluate(3, 4, 1, 4, null, new DateTimeImmutable(), 101);
    }

    public function test_impossible_counts_are_rejected(): void
    {
        $this->expectException(InvalidArgumentException::class);
        (new LearnerMasteryProfile())->evaluate(3, 2, 1, 4, null, new DateTimeImmutable());
    }
}
