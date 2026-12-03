# Laravel API contract test coverage

**Canonical contract:** `docs/api/openapi.yaml`  
**Compatibility policy:** Spring Boot remains the production writer; Laravel is a secondary compatibility implementation and must not independently write production data.

This document records the Laravel feature-test evidence that should accompany shared API changes. It is a test inventory, not a claim that every OpenAPI operation has complete parity.

## Existing feature-test evidence

| Contract area | Laravel test evidence | Required behavior |
|---|---|---|
| Error envelope | `tests/Feature/ApiErrorHttpParityTest.php` | Stable code/message envelope; field errors on validation; internal exception details hidden |
| Authentication | `tests/Feature/ExpiredTokenAuthenticationTest.php` | Missing/expired credentials return the shared unauthenticated response |
| Academy identity | `tests/Feature/ResolveAcademyAppContextTest.php` | Registered app identity is resolved server-side; partial headers and cross-academy overrides are rejected |
| Release policy | `tests/Feature/AppReleasePolicyControllerTest.php` | App status and release eligibility follow the registered release policy |
| Learner library | `tests/Feature/LearnerLibraryControllerTest.php` | Authenticated library access and learner ownership boundaries |
| Study plans | `tests/Feature/StudyPlanControllerTest.php` | Learner plan responses follow the documented API shape |
| Privacy lifecycle | `tests/Feature/LearnerPrivacyControllerTest.php` | Export/deletion operations remain authenticated and auditable |

## Pagination parity checklist

For every shared list endpoint, tests should assert all of the following against the OpenAPI contract:

1. The default page and page size are deterministic.
2. Explicit page values are one-based and invalid values return the documented validation envelope.
3. Page size is bounded by the server; oversized requests cannot force unbounded database reads.
4. The response reports the same pagination metadata names and types as Spring Boot.
5. Sorting is stable when multiple rows share the primary sort key.
6. Filtering is applied before pagination, and totals describe the filtered result set.
7. Empty pages return an empty collection and valid metadata rather than a not-found response.
8. Authenticated list results are scoped to the requesting learner and resolved academy.

## Change control

- Add or update the relevant Laravel feature test whenever a shared endpoint changes.
- Run the Laravel API CI workflow before merging.
- For parity-required features, record the corresponding Spring Boot test and OpenAPI operation in `docs/api/BACKEND_PARITY_MATRIX.md`.
- Mark intentional Laravel gaps explicitly; do not infer parity from matching route names alone.
- Do not introduce Laravel production writes while Spring Boot is the designated production writer.
