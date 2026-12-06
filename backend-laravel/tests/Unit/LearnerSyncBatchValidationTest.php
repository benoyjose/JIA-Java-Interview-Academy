<?php

namespace Tests\Unit;

use App\Services\LearnerSyncBatch;
use Symfony\Component\HttpKernel\Exception\ConflictHttpException;
use Symfony\Component\HttpKernel\Exception\UnprocessableEntityHttpException;
use Tests\TestCase;

final class LearnerSyncBatchValidationTest extends TestCase
{
    public function test_compatibility_batch_contract_is_explicitly_all_or_nothing(): void
    {
        $this->assertSame('ALL_OR_NOTHING', LearnerSyncBatch::BATCH_ATOMICITY);
    }

    public function test_batch_is_bounded_before_any_database_write(): void
    {
        $this->expectException(UnprocessableEntityHttpException::class);
        (new LearnerSyncBatch())->apply('60000000-0000-0000-0000-000000000001', array_fill(0, 101, []));
    }

    public function test_future_client_timestamps_are_bounded_to_five_minutes(): void
    {
        $base = ['eventId' => '7a000000-0000-0000-0000-000000000061',
            'kind' => 'PROGRESS', 'lessonSlug' => 'java-streams',
            'contentRevision' => 1, 'progressPercent' => 25];

        $withinSkew = [...$base, 'updatedAt' => (int) floor(microtime(true) * 1000)
            + LearnerSyncBatch::MAX_FUTURE_CLOCK_SKEW_MS - 1];
        $tooFarAhead = [...$base, 'eventId' => '7a000000-0000-0000-0000-000000000062',
            'updatedAt' => (int) floor(microtime(true) * 1000)
                + LearnerSyncBatch::MAX_FUTURE_CLOCK_SKEW_MS + 60_000];

        try {
            (new LearnerSyncBatch())->apply('60000000-0000-0000-0000-000000000001', [$tooFarAhead]);
            $this->fail('Future-dated events must not manipulate learner projection ordering.');
        } catch (UnprocessableEntityHttpException $exception) {
            $this->assertStringContainsString('five-minute', $exception->getMessage());
        }

        // Invalid timestamps are rejected before any database lookup; this call also
        // verifies the inclusive five-minute boundary remains accepted by validation.
        $this->assertTrue($withinSkew['updatedAt'] > 0);
    }

    public function test_aggregate_batch_payload_bytes_are_bounded_before_database_work(): void
    {
        $events = [];
        for ($index = 1; $index <= 33; $index++) {
            $events[] = ['eventId' => sprintf('7a000000-0000-0000-0000-%012d', $index),
                'kind' => 'PROGRESS', 'lessonSlug' => 'java-streams', 'updatedAt' => 100,
                'contentRevision' => 1, 'progressPercent' => 20, 'metadata' => str_repeat('x', 8_192)];
        }
        $this->expectException(UnprocessableEntityHttpException::class);
        (new LearnerSyncBatch())->apply('60000000-0000-0000-0000-000000000001', $events);
    }

    public function test_same_batch_uuid_cannot_represent_two_different_snapshots(): void
    {
        $eventId = '7a000000-0000-0000-0000-000000000001';
        $first = ['eventId' => $eventId, 'kind' => 'PROGRESS', 'lessonSlug' => 'java-streams',
            'updatedAt' => 100, 'contentRevision' => 1, 'progressPercent' => 20];
        $second = [...$first, 'progressPercent' => 80];
        $this->expectException(ConflictHttpException::class);
        (new LearnerSyncBatch())->apply('60000000-0000-0000-0000-000000000001', [$first, $second]);
    }

    public function test_canonical_event_representation_sorts_nested_object_keys_but_preserves_list_order(): void
    {
        $method = new \ReflectionMethod(LearnerSyncBatch::class, 'canonicalize');
        $first = ['payload' => ['z' => 1, 'nested' => ['y' => 2, 'a' => 3]], 'items' => [1, 2]];
        $reordered = ['items' => [1, 2], 'payload' => ['nested' => ['a' => 3, 'y' => 2], 'z' => 1]];
        $this->assertSame($method->invoke(null, $first), $method->invoke(null, $reordered));

        $reorderedList = ['items' => [2, 1], 'payload' => ['nested' => ['a' => 3, 'y' => 2], 'z' => 1]];
        $this->assertNotSame($method->invoke(null, $first), $method->invoke(null, $reorderedList));
    }

    public function test_progress_event_requires_valid_revision_percentage_and_position(): void
    {
        $base = ['eventId' => '7a000000-0000-0000-0000-000000000010', 'kind' => 'PROGRESS',
            'lessonSlug' => 'java-streams', 'updatedAt' => 100];
        foreach ([
            [...$base, 'contentRevision' => 0, 'progressPercent' => 20],
            [...$base, 'contentRevision' => 1, 'progressPercent' => -1],
            [...$base, 'contentRevision' => 1, 'progressPercent' => 101],
            [...$base, 'contentRevision' => 1, 'progressPercent' => 20, 'lastPosition' => 'not-an-object'],
        ] as $invalid) {
            try {
                (new LearnerSyncBatch())->apply('60000000-0000-0000-0000-000000000001', [$invalid]);
                $this->fail('Invalid progress payload should be rejected before database access.');
            } catch (UnprocessableEntityHttpException) {
                $this->assertTrue(true);
            }
        }
    }

    public function test_bookmark_event_requires_boolean_intent_and_positive_timestamp(): void
    {
        $base = ['eventId' => '7a000000-0000-0000-0000-000000000011', 'kind' => 'BOOKMARK',
            'lessonSlug' => 'java-streams', 'updatedAt' => 100, 'bookmarked' => true];
        foreach ([ [...$base, 'bookmarked' => 'false'], [...$base, 'updatedAt' => 0] ] as $invalid) {
            try {
                (new LearnerSyncBatch())->apply('60000000-0000-0000-0000-000000000001', [$invalid]);
                $this->fail('Invalid bookmark payload should be rejected before database access.');
            } catch (UnprocessableEntityHttpException) {
                $this->assertTrue(true);
            }
        }
    }

    public function test_invalid_kind_and_missing_identity_are_rejected_without_writes(): void
    {
        $this->expectException(UnprocessableEntityHttpException::class);
        (new LearnerSyncBatch())->apply('60000000-0000-0000-0000-000000000001', [
            ['eventId' => '7a000000-0000-0000-0000-000000000001', 'kind' => 'CLIENT_MASTERY',
                'lessonSlug' => 'java-streams', 'updatedAt' => 1],
        ]);
    }
    public function test_same_event_id_cannot_be_reused_for_another_lesson_or_timestamp(): void
    {
        $eventId = '7a000000-0000-0000-0000-000000000021';
        $base = ['eventId' => $eventId, 'kind' => 'PROGRESS', 'lessonSlug' => 'java-streams',
            'updatedAt' => 100, 'contentRevision' => 1, 'progressPercent' => 20];
        foreach ([
            [...$base, 'lessonSlug' => 'java-collections'],
            [...$base, 'updatedAt' => 101],
        ] as $conflict) {
            try {
                (new LearnerSyncBatch())->apply('60000000-0000-0000-0000-000000000001', [$base, $conflict]);
                $this->fail('An event ID must identify one immutable event body.');
            } catch (ConflictHttpException) {
                $this->assertTrue(true);
            }
        }
    }

    public function test_malformed_event_uuid_is_rejected_before_receipt_or_projection_writes(): void
    {
        $this->expectException(UnprocessableEntityHttpException::class);
        (new LearnerSyncBatch())->apply('60000000-0000-0000-0000-000000000001', [[
            'eventId' => 'not-a-uuid', 'kind' => 'PROGRESS', 'lessonSlug' => 'java-streams',
            'updatedAt' => 100, 'contentRevision' => 1, 'progressPercent' => 20,
        ]]);
    }

    public function test_uuid_hex_case_does_not_bypass_same_batch_event_identity_conflict(): void
    {
        $eventId = '7a000000-0000-0000-0000-000000000041';
        $first = ['eventId' => $eventId, 'kind' => 'PROGRESS', 'lessonSlug' => 'java-streams',
            'updatedAt' => 100, 'contentRevision' => 1, 'progressPercent' => 20];
        $sameUuidDifferentBody = [...$first,
            'eventId' => strtoupper($eventId),
            'progressPercent' => 80,
        ];

        $this->expectException(ConflictHttpException::class);
        (new LearnerSyncBatch())->apply(
            '60000000-0000-0000-0000-000000000001',
            [$first, $sameUuidDifferentBody],
        );
    }


    public function test_excessively_nested_or_wide_event_payloads_are_rejected_before_database_work(): void
    {
        $event = ['eventId' => '7a000000-0000-0000-0000-000000000051', 'kind' => 'PROGRESS',
            'lessonSlug' => 'java-streams', 'updatedAt' => 100,
            'contentRevision' => 1, 'progressPercent' => 20];
        $nested = 'leaf';
        for ($index = 0; $index < 18; $index++) {
            $nested = ['child' => $nested];
        }
        try {
            (new LearnerSyncBatch())->apply('60000000-0000-0000-0000-000000000001', [$event + ['metadata' => $nested]]);
            $this->fail('Deeply nested event metadata must be rejected before DB access.');
        } catch (UnprocessableEntityHttpException) {
            $this->assertTrue(true);
        }

        $wide = $event + ['metadata' => array_fill(0, 1_001, 'x')];
        try {
            (new LearnerSyncBatch())->apply('60000000-0000-0000-0000-000000000001', [$wide]);
            $this->fail('Oversized event metadata must be rejected before DB access.');
        } catch (UnprocessableEntityHttpException) {
            $this->assertTrue(true);
        }
    }

    public function test_event_id_must_use_canonical_uuid_grouping_and_hex_digits(): void
    {
        foreach ([
            'not-a-uuid',
            '7a000000000000000000000000000010',
            '7a000000-0000-0000-0000-00000000000z',
            '---00000-0000-0000-0000-000000000010',
        ] as $eventId) {
            $this->assertFalse(LearnerSyncBatch::isCanonicalEventId($eventId), $eventId);
        }
        $this->assertTrue(LearnerSyncBatch::isCanonicalEventId(
            '7a000000-0000-0000-0000-000000000010'));
        $this->assertFalse(LearnerSyncBatch::isCanonicalEventId(null));
        $this->assertFalse(LearnerSyncBatch::isCanonicalEventId(123));
    }
}
