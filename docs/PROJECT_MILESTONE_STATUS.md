# Project milestone status

_Last updated: 2026-12-04_

## Current delivery progress

| Workstream | Completed | Total | Completion |
|---|---:|---:|---:|
| M2 learner-mastery review-state implementation batch | 5 application PRs merged | 5 application PRs | **100%** |
| Repository issue tracker | 57 closed issues | 74 tracked issues | **77.0%** |

The M2 batch above covers the Java API, Laravel compatibility API, Admin dashboard, Android client, and iOS client for canonical mastery scoring, review-due boundaries, aggregate review insights, and learner-facing mastery state. PRs #463–#467 were merged after all applicable checks passed on their latest heads.

## Milestone status and interpretation

- **M2 mastery/revision work:** the five-application implementation batch is complete (100%). The broader learner mastery/adaptive revision epic, issue [#186](https://github.com/benoyjose/JIA-Java-Interview-Academy/issues/186), remains open; do not mark the full epic or milestone complete until its end-to-end acceptance criteria and dependencies are verified.
- **Overall repository issue closure:** 57 of 74 tracked issues are closed (77.0%); 17 remain open. This is a repository-wide issue closure ratio, **not** the M2 milestone percentage.
- The repository issue results currently do not provide an explicit GitHub milestone assignment for the tracked work. Therefore, a defensible overall M2 percentage cannot be calculated from milestone metadata yet. Until work is decomposed into explicit milestone-owned issues, report the completed batch percentage separately rather than presenting the repository closure ratio as M2 progress.

## Merged M2 batch

| Application | PR | Scope |
|---|---:|---|
| Java / Spring Boot | [#463](https://github.com/benoyjose/JIA-Java-Interview-Academy/pull/463) | Mastery review timing boundaries |
| Laravel | [#464](https://github.com/benoyjose/JIA-Java-Interview-Academy/pull/464) | Canonical mastery scoring parity |
| Admin web | [#465](https://github.com/benoyjose/JIA-Java-Interview-Academy/pull/465) | Aggregate topics due for spaced review |
| Android | [#466](https://github.com/benoyjose/JIA-Java-Interview-Academy/pull/466) | Server-calculated mastery and review state |
| iOS | [#467](https://github.com/benoyjose/JIA-Java-Interview-Academy/pull/467) | Canonical mastery band and review state |

## Next implementation focus

Continue with issue [#244](https://github.com/benoyjose/JIA-Java-Interview-Academy/issues/244): finish offline learner progress reconciliation and conflict recovery. The current work extends immutable event identity checks, academy-app queue partitioning, concurrent queue safety, and admin session recovery coverage.

## Active implementation batch — offline reconciliation (#244)

The following five application PRs are open and in validation:

| Application | PR | Current slice |
|---|---:|---|
| Java / Spring Boot | [#473](https://github.com/benoyjose/JIA-Java-Interview-Academy/pull/473) | Immutable event identity regression coverage |
| Laravel | [#474](https://github.com/benoyjose/JIA-Java-Interview-Academy/pull/474) | Receipt identity conflict regression coverage |
| Admin web | [#475](https://github.com/benoyjose/JIA-Java-Interview-Academy/pull/475) | Rejected refresh rotation and session cleanup coverage |
| Android | [#476](https://github.com/benoyjose/JIA-Java-Interview-Academy/pull/476) | Offline queue partitioning by academy app |
| iOS | [#477](https://github.com/benoyjose/JIA-Java-Interview-Academy/pull/477) | Serialized offline queue mutations |

This batch is **in progress and not counted as completed** until all five PRs pass required checks on their latest heads and are merged. The previously reported M2 mastery/review batch remains 100% complete; the overall M2 milestone percentage remains unquantified until milestone issue ownership and acceptance criteria are mapped explicitly.

## Progress accounting rules

1. Count a PR as complete only after required checks pass on its latest head and it is merged.
2. Count an application slice as complete only when all five application PRs are merged.
3. Count a milestone as complete only when all issues assigned to that milestone and its acceptance criteria are closed/verified.
4. Keep repository-wide issue closure, batch completion, and milestone completion as separate metrics.
