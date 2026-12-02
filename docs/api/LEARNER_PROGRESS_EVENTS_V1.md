# Learner Progress Event Contract (v1)

Issue #189 contract/schema slice. Mastery remains server-derived and is never accepted from clients.

## Event envelope
The single-event endpoint and atomic batch endpoint accept the same event envelope:  client-generated UUID `eventId` stable across retries; `eventType` (LESSON_STARTED, LESSON_COMPLETED, QUESTION_ANSWERED, QUIZ_SUBMITTED, BOOKMARK_CHANGED, REVIEW_COMPLETED, CONFIDENCE_RECORDED); RFC 3339 `occurredAt`; optional published `lessonSlug`; and an optional bounded object `payload`. The server fixes schema version 1 and derives authenticated `userId` and academy membership; clients do not submit these identity/scope fields.

### Confidence self-assessment
`CONFIDENCE_RECORDED` is accepted through the same authenticated append-only ledger. Its payload contains `topicSlug` and integer `confidencePercent` (0–100); the server verifies that the topic belongs to the learner's active academy. It is not a client-supplied mastery score. Identical retries use the same event ID/body and are idempotent.

## Idempotency and ordering
- Unique key: authenticated user + academy + event ID.
- Identical duplicate returns DUPLICATE and causes no second side effect.
- Reuse of an ID with a different event type, timestamp, lesson association or payload is rejected with HTTP 409.
- Events are append-only; projection updates occur in the same transaction as insertion. Bookmark state retains a separate latest-event projection row, including unbookmarked tombstones, to make out-of-order delivery deterministic.
- Client timestamps are descriptive, not authoritative. Retain server receipt time and clamp implausible timestamps for projection.
- Completion is monotonic; stale progress cannot regress completed state or newer content revision.
- Progress and bookmark projections use the event-time tuple `(occurredAt, eventId)` with UUID as a deterministic tie-break; older events remain in the append-only ledger but cannot overwrite newer projected state. Bookmark projection tombstones preserve the latest unbookmarked state so delayed older bookmark events cannot resurrect it.

## Request and retry behavior
Both single-event and batch ingestion are implemented. `POST /me/progress-events` returns one receipt; `POST /me/progress-events/batch` accepts 1–100 events and returns `events`, `acceptedCount`, and `duplicateCount`. Each receipt contains the original `eventId`, `ACCEPTED` or `DUPLICATE`, and `occurredAt`. The batch is processed in one Spring transaction: an invalid event or conflicting reuse of an event ID fails the request rather than returning a partial per-item rejection list. Identical retries retain their original IDs and bodies. Validation and authorization failures are permanent; network, 408, 429 and 5xx are retryable with exponential backoff and jitter.

## Privacy and tenant isolation
Scope all access by authenticated user and academy. Never accept client mastery, answer keys, credentials, raw device identifiers, or unnecessary personal data. The service rejects payloads above 8 KiB; the database also applies a 16 KiB storage constraint.

## Delivery boundary
The ledger and single-event Spring Boot ingestion service are implemented. Batch ingestion and paginated event history are implemented. Android persists coalesced progress/bookmark snapshots and uses the batch receipt parser before acknowledging rows. Remaining offline work is cross-client reconciliation, actionable conflict UX and end-to-end concurrency/process-death coverage (tracked separately under M2).
