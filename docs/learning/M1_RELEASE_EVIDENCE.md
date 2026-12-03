# M1 release evidence and verification guide

This document records how M1 (#186) is verified and where its product, API, implementation, and regression evidence lives. A green route-lint job alone is not evidence of runtime parity.

## Source-of-truth documentation

| Area | Source |
|---|---|
| Product behavior, invariants, acceptance scenarios and delivery checklist | `docs/learning/m1-mastery-and-study-plan-acceptance.md` |
| Learner mastery API semantics and evidence rules | `docs/api/LEARNER_MASTERY_V1.md` |
| OpenAPI contract | `docs/api/openapi.yaml` |
| Spring Boot / Laravel capability status and known gaps | `docs/api/BACKEND_PARITY_MATRIX.md` |
| Daily/weekly goal, session idempotency, local-day and streak semantics | `docs/features/LEARNING_COMMITMENT_PROGRESS.md` |
| Laravel study-plan compatibility behavior | `docs/features/LARAVEL_DAILY_LEARNING_PLAN_V2.md` |
| Laravel commitment API compatibility behavior | `docs/features/LARAVEL_LEARNER_COMMITMENT_API_V3.md` |
| Android offline attempt/cache and reconciliation behavior | `docs/features/ANDROID_OFFLINE_ATTEMPT_JOURNAL_V3.md` and `docs/sync/m2-offline-event-reconciliation.md` |

Update the relevant source document in the same PR whenever a contract, invariant, user-visible state, operational behavior, or known parity status changes. Avoid copying the same normative rule into multiple documents; link to its canonical source instead.

## Verification gates

Run from the repository root. These commands mirror `.github/workflows/android-ci.yml`:

```bash
gradle -p android :app:testDebugUnitTest --no-daemon
gradle -p android :app:lintDebug --no-daemon
gradle -p android :app:assembleDebug --no-daemon
gradle -p android :app:assembleRelease --no-daemon
gradle -p android :app:connectedDebugAndroidTest --no-daemon --info
```

The PR release gate also requires the JIA Backend CI, Laravel API CI, OpenAPI contract lint, container image build, and container build/staging workflow to complete successfully. Record the commit SHA and link each workflow run in the PR or milestone evidence before merge.

## Failure triage and evidence policy

- Treat a failed workflow as a release blocker until its failed job and failing step are identified.
- Preserve test XML, Gradle reports, emulator diagnostics, and relevant job logs before changing code.
- Distinguish product/test assertion failures from runner, emulator, dependency-resolution, and external-service failures. Do not label a failure transient unless a rerun of the same commit or equivalent reproducible evidence supports that conclusion.
- For dependency download errors, capture the artifact coordinate/repository, exception cause, and whether the same test task passes on a clean retry. Do not suppress tests or weaken assertions to make CI green.
- After a fix, record the cause, changed files, commit SHA, affected test(s), and successful rerun evidence in the PR timeline. Update this guide only for durable recurring diagnostic procedures, not one-off run IDs.
- Do not merge while any required check is pending, failed, cancelled, or skipped unexpectedly.

## M1 completion evidence

M1 is complete only when:
1. The acceptance scenarios in the M1 acceptance document have implementation and automated regression evidence.
2. Spring Boot remains the canonical production writer for learner plans and commitment receipts; Laravel compatibility behavior and explicit gaps are accurately reflected in the parity matrix.
3. OpenAPI and backend route/contract checks pass, with runtime behavior covered by backend and Laravel tests.
4. Android unit tests, lint, debug/release APK assembly, and emulator Compose acceptance tests pass on the same PR head commit.
5. The PR is merged, mainline checks pass on the merge commit, and issue #186 is closed only after that verification.

## Current CI observation (2026-12-03)

A push-triggered Android build on commit `43e38ffa1e7cf27a733934d65d1d86cabc883527` reported 29 unit-test failures with a shared `MavenArtifactFetcher.java:129` / `HttpURLConnection` dependency-fetch exception. The Android PR-triggered run for the same commit subsequently passed its unit-test and lint steps and completed debug/release APK assembly. This difference is recorded as an observed run discrepancy, **not** as a confirmed root cause or proof that the earlier failure was harmless. Emulator instrumentation was still running at the time this note was written; M1 merge remains blocked until its terminal result is reviewed.
