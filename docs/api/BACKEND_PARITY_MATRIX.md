# Spring Boot–Laravel parity matrix

**Production writer:** Spring Boot. Laravel is a compatibility implementation only; it must not run as a second production writer. This matrix is the review checklist for shared capabilities, not a claim that every feature is already equivalent.

## Status meanings

- **Parity-required** — both backends implement the documented shared contract and must pass equivalent contract tests before release.
- **Spring-first** — production capability belongs to Spring Boot; Laravel is intentionally not a release blocker until explicitly promoted.
- **Gap** — a known mismatch or missing evidence; include a linked issue and do not mark complete based on route presence alone.

## Capability inventory

| Capability | Contract / route family | Spring Boot evidence | Laravel evidence | Policy / follow-up |
|---|---|---|---|---|
| Authentication and session | `/auth/*`, `/me` | `backend/src/main/java/com/jia/academy/auth` | `backend-laravel/app/Http/Controllers/Api/V1/AuthController.php`, federated and OTP controllers | Parity-required; #6 |
| Public catalogue | `/technologies`, `/categories`, `/lessons`, public search | `backend/src/main/java/com/jia/academy/catalogue` | `backend-laravel/app/Http/Controllers/Api/V1/CatalogueController.php` | Parity-required for documented routes; #226 |
| Assessment lifecycle | `/quiz-attempts/*`, performance/history | `backend/src/main/java/com/jia/academy/assessment` | `backend-laravel/app/Http/Controllers/Api/V1/QuizController.php` | Parity-required; assess #226 |
| Learner progress snapshots and legacy sync | Spring `/me/progress-snapshot`, `/me/lesson-progress`; Laravel `/me/lesson-progress`, `/me/progress-sync/batch` | `LearnerProgressSnapshotController`, `LearningController` | `LearnerLibraryController.php`, `LearnerSyncController.php` | Gap: different batch envelopes, receipt semantics and event ledger; #189/#244/#226 |
| Progress event ledger and reconciliation | Spring `/me/progress-events`, `/me/progress-events/batch`, `/me/progress-events/history`; Laravel `/me/progress-events/batch` plus legacy `/me/progress-sync/batch` | `ProgressEventController`, `ProgressEventService` | `ProgressEventController.php`, `LearnerProgressEventLedger.php`; additive shared-schema migration | Gap: Laravel batch ledger adapter is implemented in this PR, but history pagination, full parity integration tests and production-writer approval remain open; Spring remains the only production writer; #189/#244/#226 |
| Privacy export | `/me/privacy/export` | `backend/src/main/java/com/jia/academy/privacy` | `LearnerPrivacyController.php` | Parity-required; #195 |
| Learner device-token lifecycle | `POST/DELETE /me/device-tokens` | `LearnerDeviceTokenController` registers/refreshes Android/iOS tokens and owner-scoped revocation; raw tokens are omitted from responses | No equivalent route | Spring-first; token registration is not a shared production capability until a Laravel parity decision is approved; #222/#226 |
| Study plan and commitment | `/me/study-plan`, `/me/commitment*`, `/me/reminder-preferences` | `StudyPlanController`, `LearnerCommitmentController`, `LearnerGoalProgression`; reason-coded plans, prerequisite unlocks, timezone-aware streaks and weekly targets | `StudyPlanController.php`, `LearnerCommitmentController.php`, `LearnerGoalProgression.php`; compatibility implementation mirrors response and idempotency semantics | Gap: progress-event ingestion and receipt parity remain Spring-first; Laravel has endpoint behavior tests for study-plan and commitment compatibility, while Spring Boot remains the canonical production writer; #186/#226 |
| Academy app identity / tenant isolation | Registered app context and academy-owned resources | `AcademyAppContextInterceptor`, `LearnerAcademyContext`, academy-scoped services | No equivalent registered-app context enforcement demonstrated | Spring-first; Laravel tenant enforcement remains a documented gap; #221/#226 |
| Editorial authoring, review, release | `/admin/lessons*`, review and publication | `backend/src/main/java/com/jia/academy/content` | Lesson import routes exist; full workflow equivalence not established | Spring-first; #187/#190 |
| Subscription entitlement | Purchase verification and entitlement lifecycle | Contract and implementation evidence to be reviewed | No parity claim | Spring-first; #220 |
| Offline content manifests | `GET /content/releases/latest`, `GET /content/releases/{version}`, `GET /content/releases/{version}/lessons/{slug}` | Spring Boot creates immutable academy-scoped manifests with SHA-256 and exact UTF-8 `byteSize`; entitlement-filtered manifest and lesson reads | No release-manifest or immutable package-download handlers; guarded by `OfflineContentSpringFirstBoundaryTest` | Spring-first; #219. Mobile clients use the canonical Spring API; Laravel must not become a second content-release writer without an explicit parity decision and shared entitlement/ownership tests |

## Release review rules

1. Route parity scripts prove only that literal routes are represented in OpenAPI. They do **not** prove matching validation, authorization, pagination, ownership, error envelopes, transaction semantics, or persistence behavior.
2. For each parity-required change, PR authors must list both implementations, the OpenAPI operation IDs, and tests for success, invalid input, unauthenticated access, ownership/academy denial, and pagination where applicable.
3. Any intentional difference must be recorded in this matrix with its rationale and issue. Do not silently downgrade a parity-required capability.
4. Shared-schema migrations must be additive/backward-compatible while both codebases remain maintained. Spring Boot remains the sole production writer.
5. Update this matrix when a capability changes status; reviewers should reject unsupported “parity complete” claims.
