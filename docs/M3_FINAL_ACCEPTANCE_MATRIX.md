# M3 final acceptance matrix

This document tracks remaining M3 closure evidence. A PR merge is an implementation increment, not proof that its parent issue is complete. Mark a row complete only after the entire linked issue acceptance list is demonstrated in code, automated tests, and release evidence.

## Consolidated parent implementation PR

The single consolidated parent-requirements PR adds authenticated learner device-token registration, account-safe token reassignment, owner-scoped revocation, revoke-all for logout/account removal, database uniqueness and automated validation tests for #222. This is one delivery increment, not closure of every parent issue.

## Parent issue closure gates

### #244 — offline progress reconciliation
- [ ] Queue states and receipt semantics cover accepted, duplicate, retryable, permanent rejection, and user-action outcomes.
- [ ] Process death and expired sending lease recovery are demonstrated on Android and iOS.
- [ ] Partial receipts, rollback, 409 conflicts, auth expiry, account/academy changes and schema rejection are tested end-to-end.
- [ ] No queued event is lost before confirmed receipt or explicit learner reset.

### #219 — offline content lifecycle
- [ ] Interrupted downloads resume from durable byte checkpoints.
- [ ] Manifest revision, checksum and byte size are verified before cache activation.
- [ ] Last-known-good content survives failed refreshes.
- [ ] Revocation, entitlement expiry, storage limits, eviction and offline state UX are covered.
- [ ] Android/iOS behavior is contract-tested.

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
- [ ] Provider delivery adapter and idempotent delivery ledger/outbox.
- [ ] Scheduler respects timezone, DST, quiet hours, opt-out and stale-progress suppression.
- [ ] Android notification channels/permission UX and iOS parity evidence.

### #11 / #226 — release readiness and backend parity
- [ ] Canonical OpenAPI contract is tested against required implementations.
- [ ] Android tests/lint/release build, backend integration, security scanning and staging smoke tests are required CI gates.
- [ ] Backup restore drill, rollback procedure, secrets handling and observability evidence are documented.
- [ ] Spring Boot remains the sole production writer unless an explicit architecture decision changes that boundary.

## Reporting rule

Do not infer an M3 percentage from PR count. There is no formal M3 GitHub milestone denominator. Report merged PR count, parent issues fully closed against acceptance criteria, outstanding acceptance criteria, and release-readiness blockers separately.

M3 is complete only when the required parent issue acceptance evidence is verified and no in-scope blocker remains.
