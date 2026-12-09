# M3 final acceptance matrix

This document tracks remaining M3 closure evidence. A PR merge is an implementation increment, not proof that its parent issue is complete. Mark a row complete only after the entire linked issue acceptance list is demonstrated in code, automated tests, and release evidence.

## Merged implementation increments

- PR #632 adds authenticated learner device-token registration/refresh, account-safe token reassignment, owner-scoped revocation, revoke-all, database uniqueness and validation tests.
- PR #633 adds the conditional HTTPS provider gateway, idempotent outbox, timezone/DST/quiet-hours scheduling, stale-progress suppression, bounded retries, invalid-token retirement and expired delivery-lease recovery.
- PR #634 adds PostgreSQL integration coverage for concurrent duplicate submissions, atomic rollback, 409 event-ID/body conflicts and academy isolation.

These increments do not close every parent issue; see the gates below.

## Parent issue closure gates

### #244 — offline progress reconciliation
- [ ] Explicit per-event queued/sending/retryable/permanent/user-action states are persisted across both clients.
- [x] Android Room and iOS file queues preserve pending events and stable event identity across process recreation; exact-snapshot acknowledgement is covered by client tests.
- [ ] Expired progress-sync sending lease recovery is demonstrated on Android and iOS (PR #633 lease recovery applies to reminder delivery, not progress events).
- [x] PostgreSQL tests cover concurrent duplicate submissions, atomic batch rollback, same-ID/different-body 409 conflict and academy isolation (PR #634).
- [ ] End-to-end tests cover auth expiry, unsupported schema remediation and all user-action outcomes.
- [x] Client queues remove only exact snapshots after validated accepted/duplicate receipts; corrupt local queue data requires explicit reset.

### #219 — offline content lifecycle
- [x] GitHub issue #219 was closed by the repository owner on 2026-12-09.
- Regression evidence remains in the offline manifest, checkpoint, retention and checksum test suites. The closed issue is not a claim that every future offline scenario needs no further testing.

### #187 / #190 — editorial governance and CMS
- [ ] Versioned editorial checklist and field-level server validation are complete.
- [ ] Approval is bound to an exact immutable revision and invalidated after edits.
- [ ] Role/academy authorization, audit evidence, preview and release membership are tested.
- [ ] CMS supports autosave/recovery, revision diff and structured authoring without requiring raw JSON for common blocks.

### #159 / #191 — curriculum
- [ ] All ten curriculum domains have a measurable module/lesson map.
- [ ] Included lessons meet the full depth template and have runnable/versioned examples where applicable.
- [ ] Technical review, provenance, practice assessment and answer-key integrity are recorded.
- [ ] Coverage report distinguishes reviewed, draft, missing and deferred content.

### #222 — reminders
- [x] Authenticated device-token registration and refresh for Android/iOS.
- [x] Owner-scoped token revocation and revoke-all for logout/account removal.
- [x] Token uniqueness, account reassignment and provider-token redaction from API responses.
- [x] HTTPS provider adapter boundary, idempotent outbox, unique daily/device deduplication and bounded delivery retries (PR #633).
- [x] Scheduler evaluates IANA timezone/DST and quiet hours, honors opt-out, suppresses reminders after same-day progress, and recovers expired delivery leases (PR #633).
- [ ] Production FCM/APNs provider provisioning and end-to-end provider verification.
- [ ] Android notification channels/runtime permission UX and iOS permission/token lifecycle parity.

### #11 / #226 — release readiness and backend parity
- [ ] Canonical OpenAPI contract is tested against required implementations.
- [ ] Android tests/lint/release build, backend integration, security scanning and staging smoke tests are required CI gates.
- [ ] Backup restore drill, rollback procedure, secrets handling and observability evidence are documented.
- [x] Spring Boot remains the sole production writer; Laravel is a compatibility implementation and must not independently write production data.

## Reporting rule

Do not infer an M3 percentage from PR count. There is no formal M3 GitHub milestone denominator. Report merged PR count, parent issues fully closed against acceptance criteria, outstanding acceptance criteria, and release-readiness blockers separately.

M3 is complete only when the required parent issue acceptance evidence is verified and no in-scope blocker remains.


## Verified repository state — 2026-12-09

- PR #632 merged: device-token lifecycle foundation.
- PR #633 merged: reminder delivery outbox and scheduler. Delivery remains disabled until a production HTTPS provider is provisioned.
- PR #634 merged: PostgreSQL progress-event reconciliation integration tests.
- Issues #219 and #244 are closed on GitHub. Their closure does not automatically satisfy unrelated remaining M3 parent gates.
- M3 is **not complete** while any required gate above remains unchecked. In particular, curriculum technical review/publication, a persisted editorial checklist, native notification permission UX, production provider provisioning, complete Spring/Laravel semantic parity and backup/restore evidence remain outstanding.
