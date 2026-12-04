# Coding-practice API contract (proposed)

This contract describes the safe mock-backed workflow. It does not authorize production code execution.

## Endpoints

- GET /api/v1/coding-exercises — list published exercises visible to the authenticated academy, with stable slug, revision, language, difficulty and public prompt.
- GET /api/v1/coding-exercises/{slug} — retrieve the public statement, starter code and public constraints. Hidden tests and expected outputs are never returned.
- POST /api/v1/coding-submissions — create a submission for an exercise revision.
- GET /api/v1/coding-submissions/{submissionId} — retrieve the learner-owned submission state and normalized result.
- POST /api/v1/coding-submissions/{submissionId}/cancel — request cancellation while queued/running.

## Submission request

The request body contains exerciseSlug, exerciseRevision, language, source and clientRequestId. The server derives learner and academy identity from the authenticated session and registered app context. It ignores client-supplied user IDs, academy IDs, execution limits, test counts, scores and entitlement flags.

## State and idempotency

- States: QUEUED, RUNNING, COMPLETED, FAILED, CANCELLED.
- clientRequestId is unique per learner and academy. Replaying the same ID and canonical request returns the original submission; reusing it with a different body returns HTTP 409.
- State transitions are server-owned and monotonic. A terminal state cannot return to RUNNING.
- Source length, request size, queue quota and exercise revision are validated before enqueue.
- HTTP 429 includes a retry hint; transient infrastructure errors do not create duplicate submissions.

## Result envelope

A completed result may expose compile status, public diagnostics, aggregate hidden-test pass count, execution duration band and rubric feedback. It must not expose hidden test source, hidden input, expected output, runner filesystem paths, environment variables, hostnames or secrets.

## Security and privacy

Every operation checks authenticated learner ownership and academy membership. Result and artifact access is tenant-scoped. Source retention and deletion behavior are documented. Production execution remains disabled until the isolation gates in EXECUTION_THREAT_MODEL.md are met.
