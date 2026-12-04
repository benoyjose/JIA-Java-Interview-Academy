<?php

namespace App\Services;

use DateTimeImmutable;

use Illuminate\Support\Facades\DB;
use Symfony\Component\HttpKernel\Exception\ConflictHttpException;
use Symfony\Component\HttpKernel\Exception\NotFoundHttpException;
use Symfony\Component\HttpKernel\Exception\UnprocessableEntityHttpException;

/**
 * Laravel compatibility implementation of the canonical Spring progress-event ledger.
 * Spring Boot remains the only production writer; this service exists for parity and
 * contract testing and must not be enabled as a second production write path.
 */
final class LearnerProgressEventLedger
{
    public const ATOMICITY = 'ALL_OR_NOTHING';
    public const MAX_EVENTS = 100;
    public const MAX_BATCH_BYTES = 262144;
    public const MAX_EVENT_PAYLOAD_BYTES = 8192;
    private const TYPES = ['LESSON_STARTED', 'LESSON_COMPLETED', 'QUESTION_ANSWERED',
        'QUIZ_SUBMITTED', 'BOOKMARK_CHANGED', 'REVIEW_COMPLETED', 'CONFIDENCE_RECORDED'];

    public function appendBatch(string $userId, string $academyId, array $events): array
    {
        $this->assertMembership($userId, $academyId);
        if ($events === [] || count($events) > self::MAX_EVENTS) {
            throw new UnprocessableEntityHttpException('Batch must contain between 1 and 100 progress events.');
        }
        $normalized = [];
        $seen = [];
        $bytes = 0;
        foreach ($events as $event) {
            $event = $this->validateEvent($event);
            $payloadBytes = strlen(json_encode($event['payload'] === [] ? (object) [] : $event['payload'], JSON_THROW_ON_ERROR | JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES));
            if ($payloadBytes > self::MAX_EVENT_PAYLOAD_BYTES) {
                throw new UnprocessableEntityHttpException('Event payload must be an object up to 8 KiB.');
            }
            $bytes += $payloadBytes;
            if ($bytes > self::MAX_BATCH_BYTES) {
                throw new UnprocessableEntityHttpException('Batch event payloads exceed the 256 KiB aggregate limit.');
            }
            $id = $event['eventId'];
            if (isset($seen[$id]) && $seen[$id] !== $event) {
                throw new ConflictHttpException('PROGRESS_EVENT_ID_CONFLICT: batch reuses an event ID with different content.');
            }
            $seen[$id] = $event;
            $normalized[] = $event;
        }

        return DB::transaction(function () use ($userId, $academyId, $normalized): array {
            $receipts = [];
            foreach ($normalized as $event) {
                $receipts[] = $this->appendOne($userId, $academyId, $event);
            }
            return [
                'atomicity' => self::ATOMICITY,
                'events' => $receipts,
                'acceptedCount' => count(array_filter($receipts, fn (array $r): bool => $r['status'] === 'ACCEPTED')),
                'duplicateCount' => count(array_filter($receipts, fn (array $r): bool => $r['status'] === 'DUPLICATE')),
            ];
        }, 3);
    }

    private function appendOne(string $userId, string $academyId, array $event): array
    {
        $lesson = null;
        if (!empty($event['lessonSlug'])) {
            $lesson = DB::table('lessons')
                ->join('categories', 'categories.id', '=', 'lessons.category_id')
                ->join('technologies', 'technologies.id', '=', 'categories.technology_id')
                ->where('lessons.slug', $event['lessonSlug'])
                ->where('lessons.status', 'PUBLISHED')
                ->where('technologies.academy_id', $academyId)
                ->first(['lessons.id', 'lessons.published_revision_id']);
            if ($lesson === null) {
                throw new NotFoundHttpException('Published lesson not found in the active academy.');
            }
        }
        if ($event['eventType'] === 'CONFIDENCE_RECORDED') {
            $topic = DB::table('categories')
                ->join('technologies', 'technologies.id', '=', 'categories.technology_id')
                ->where('categories.slug', $event['payload']['topicSlug'])
                ->where('technologies.academy_id', $academyId)->exists();
            if (!$topic) throw new NotFoundHttpException('Topic not found in the active academy.');
        }

        $payload = $this->canonicalize($event['payload']);
        $payloadJson = json_encode($payload === [] ? (object) [] : $payload, JSON_THROW_ON_ERROR | JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
        $occurredAt = $event['occurredAt'];
        $inserted = DB::table('learner_progress_events')->insertOrIgnore([
            'event_id' => $event['eventId'], 'user_id' => $userId, 'academy_code' => $academyId,
            'event_type' => $event['eventType'], 'schema_version' => 1,
            'occurred_at' => $occurredAt, 'lesson_id' => $lesson?->id,
            'payload' => $payloadJson, 'received_at' => now(),
        ]);
        if ($inserted === 0) {
            $prior = DB::table('learner_progress_events')->where('user_id', $userId)
                ->where('academy_code', $academyId)->where('event_id', $event['eventId'])->first();
            $same = $prior !== null
                && $prior->event_type === $event['eventType']
                && (new DateTimeImmutable((string) $prior->occurred_at))->format('U.u') === (new DateTimeImmutable($occurredAt))->format('U.u')
                && $prior->lesson_id === ($lesson?->id)
                && $this->canonicalize((array) json_decode($prior->payload, true)) === $payload;
            if (!$same) throw new ConflictHttpException('PROGRESS_EVENT_ID_CONFLICT: event ID was already used with a different body.');
            return ['eventId' => $event['eventId'], 'status' => 'DUPLICATE', 'occurredAt' => $occurredAt];
        }

        $this->project($userId, $lesson, $event);
        return ['eventId' => $event['eventId'], 'status' => 'ACCEPTED', 'occurredAt' => $occurredAt];
    }

    private function project(string $userId, ?object $lesson, array $event): void
    {
        if ($lesson === null) return;
        $type = $event['eventType'];
        $at = $event['occurredAt'];
        $id = $event['eventId'];
        if ($type === 'BOOKMARK_CHANGED') {
            $bookmarked = $event['payload']['bookmarked'];
            DB::statement(<<<'SQL'
                INSERT INTO learner_bookmark_projection
                    (user_id,lesson_id,is_bookmarked,projection_event_at,projection_event_id,updated_at)
                VALUES (?, ?, ?, ?, ?, now())
                ON CONFLICT (user_id,lesson_id) DO UPDATE SET
                    is_bookmarked=EXCLUDED.is_bookmarked,
                    projection_event_at=EXCLUDED.projection_event_at,
                    projection_event_id=EXCLUDED.projection_event_id,
                    updated_at=now()
                WHERE (EXCLUDED.projection_event_at,EXCLUDED.projection_event_id) >
                      (learner_bookmark_projection.projection_event_at,learner_bookmark_projection.projection_event_id)
                SQL, [$userId, $lesson->id, $bookmarked, $at, $id]);
            $state = DB::table('learner_bookmark_projection')->where('user_id', $userId)
                ->where('lesson_id', $lesson->id)->value('is_bookmarked');
            if ($state) DB::table('learner_bookmarks')->insertOrIgnore(['user_id' => $userId, 'lesson_id' => $lesson->id]);
            else DB::table('learner_bookmarks')->where('user_id', $userId)->where('lesson_id', $lesson->id)->delete();
            return;
        }
        if (!in_array($type, ['LESSON_STARTED', 'LESSON_COMPLETED'], true)) return;
        $payload = $event['payload'];
        $revision = (int) $payload['contentRevision'];
        $publishedRevision = (int) DB::table('lesson_revisions')->where('id', $lesson->published_revision_id)->value('revision_number');
        if ($revision > $publishedRevision) throw new ConflictHttpException('CONTENT_REVISION_CONFLICT: refresh lesson content and retry.');
        $position = isset($payload['lastPosition']) ? json_encode($payload['lastPosition'], JSON_THROW_ON_ERROR) : null;
        $percent = (float) $payload['progressPercent'];
        DB::statement(<<<'SQL'
            INSERT INTO learner_lesson_progress
              (user_id,lesson_id,content_revision,status,progress_percent,last_position_json,completed_at,updated_at,
               projection_event_at,projection_event_id)
            VALUES (?, ?, ?, ?, ?, ?::jsonb, CASE WHEN ? >= 100 THEN now() ELSE NULL END, now(), ?, ?)
            ON CONFLICT (user_id,lesson_id) DO UPDATE SET
              content_revision=GREATEST(learner_lesson_progress.content_revision,EXCLUDED.content_revision),
              progress_percent=GREATEST(learner_lesson_progress.progress_percent,EXCLUDED.progress_percent),
              status=CASE WHEN GREATEST(learner_lesson_progress.progress_percent,EXCLUDED.progress_percent)>=100
                THEN 'COMPLETED' ELSE learner_lesson_progress.status END,
              last_position_json=CASE WHEN (EXCLUDED.content_revision,EXCLUDED.projection_event_at,EXCLUDED.projection_event_id) >
                (learner_lesson_progress.content_revision,learner_lesson_progress.projection_event_at,learner_lesson_progress.projection_event_id)
                THEN EXCLUDED.last_position_json ELSE learner_lesson_progress.last_position_json END,
              projection_event_at=CASE WHEN (EXCLUDED.content_revision,EXCLUDED.projection_event_at,EXCLUDED.projection_event_id) >
                (learner_lesson_progress.content_revision,learner_lesson_progress.projection_event_at,learner_lesson_progress.projection_event_id)
                THEN EXCLUDED.projection_event_at ELSE learner_lesson_progress.projection_event_at END,
              projection_event_id=CASE WHEN (EXCLUDED.content_revision,EXCLUDED.projection_event_at,EXCLUDED.projection_event_id) >
                (learner_lesson_progress.content_revision,learner_lesson_progress.projection_event_at,learner_lesson_progress.projection_event_id)
                THEN EXCLUDED.projection_event_id ELSE learner_lesson_progress.projection_event_id END,
              completed_at=COALESCE(learner_lesson_progress.completed_at,EXCLUDED.completed_at),
              updated_at=GREATEST(now(),learner_lesson_progress.updated_at + interval '1 microsecond')
            SQL, [$userId, $lesson->id, $revision, $percent >= 100 ? 'COMPLETED' : 'IN_PROGRESS',
                $percent, $position, $percent, $at, $id]);
    }

    private function validateEvent(mixed $event): array
    {
        if (!is_array($event) || !isset($event['eventId'], $event['eventType'], $event['occurredAt'])
            || !is_string($event['eventId']) || !preg_match('/^[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}$/i', $event['eventId'])) {
            throw new UnprocessableEntityHttpException('Each event requires a canonical UUID eventId, eventType and occurredAt.');
        }
        $event['eventId'] = strtolower($event['eventId']);
        $event['eventType'] = strtoupper(trim((string) $event['eventType']));
        if (!in_array($event['eventType'], self::TYPES, true)) throw new UnprocessableEntityHttpException('Unsupported progress event type.');
        try { $at = new DateTimeImmutable((string) $event['occurredAt']); }
        catch (\Throwable) { throw new UnprocessableEntityHttpException('occurredAt must be an ISO-8601 timestamp.'); }
        if ($at > new DateTimeImmutable('+5 minutes')) throw new UnprocessableEntityHttpException('Event timestamp exceeds allowed clock skew.');
        $event['occurredAt'] = $at->format('Y-m-d\TH:i:s.uP');
        $payload = $event['payload'] ?? [];
        if (!is_array($payload) || ($payload !== [] && array_is_list($payload))) throw new UnprocessableEntityHttpException('Event payload must be an object.');
        $nodes = 0;
        $this->validatePayload($payload, 0, $nodes);
        $event['payload'] = $payload;
        $type = $event['eventType'];
        if (in_array($type, ['LESSON_STARTED', 'LESSON_COMPLETED', 'BOOKMARK_CHANGED'], true)
            && (!isset($event['lessonSlug']) || !is_string($event['lessonSlug']) || trim($event['lessonSlug']) === '')) {
            throw new UnprocessableEntityHttpException('Projected events require lessonSlug.');
        }
        if (in_array($type, ['LESSON_STARTED', 'LESSON_COMPLETED'], true)) {
            $revision = filter_var($payload['contentRevision'] ?? null, FILTER_VALIDATE_INT);
            $percent = filter_var($payload['progressPercent'] ?? null, FILTER_VALIDATE_FLOAT);
            if ($revision === false || $revision < 1 || $percent === false || !is_finite((float) $percent)
                || $percent < 0 || $percent > 100 || (isset($payload['lastPosition']) && !is_array($payload['lastPosition']))) {
                throw new UnprocessableEntityHttpException('Progress projection payload is invalid.');
            }
            if ($type === 'LESSON_COMPLETED' && (float) $percent !== 100.0) throw new UnprocessableEntityHttpException('Completion events must report 100 percent.');
        }
        if ($type === 'BOOKMARK_CHANGED' && !is_bool($payload['bookmarked'] ?? null)) {
            throw new UnprocessableEntityHttpException('Bookmark events require boolean bookmarked.');
        }
        if ($type === 'CONFIDENCE_RECORDED'
            && (!is_string($payload['topicSlug'] ?? null) || trim($payload['topicSlug']) === ''
                || !is_int($payload['confidencePercent'] ?? null) || $payload['confidencePercent'] < 0 || $payload['confidencePercent'] > 100)) {
            throw new UnprocessableEntityHttpException('Confidence events require topicSlug and integer confidencePercent from 0 to 100.');
        }
        return $event;
    }

    private function validatePayload(array $value, int $depth, int &$nodes): void
    {
        if ($depth > 16 || ++$nodes > 1000) throw new UnprocessableEntityHttpException('Event payload exceeds nesting or node-count limits.');
        foreach ($value as $key => $item) {
            $normalized = strtolower(preg_replace('/[^a-z0-9]/i', '', (string) $key));
            foreach (['answer', 'answerkey', 'password', 'token', 'email', 'mastery', 'correctness', 'correct',
                'score', 'solution', 'submission', 'credential', 'secret', 'phone', 'authorization'] as $blocked) {
                if (str_contains($normalized, $blocked)) throw new UnprocessableEntityHttpException('Event payload contains a prohibited sensitive or authoritative field.');
            }
            if (is_array($item)) $this->validatePayload($item, $depth + 1, $nodes);
        }
    }

    private function canonicalize(array $value): array
    {
        foreach ($value as $key => $item) if (is_array($item)) $value[$key] = $this->canonicalize($item);
        if (!array_is_list($value)) ksort($value, SORT_STRING);
        return $value;
    }

    private function assertMembership(string $userId, string $academyId): void
    {
        if (!DB::table('academy_memberships')->where('user_id', $userId)->where('academy_id', $academyId)->where('status', 'ACTIVE')->exists()) {
            abort(403, 'Learner is not an active member of the requested academy.');
        }
    }
}
