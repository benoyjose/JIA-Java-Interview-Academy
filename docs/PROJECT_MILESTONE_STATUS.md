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

Continue with issue [#219](https://github.com/benoyjose/JIA-Java-Interview-Academy/issues/219): complete offline content integrity and version reconciliation. The latest batch adds server-side manifest guardrails, atomic Android cache activation, iOS store serialization, and a bounded bulk-publishing workflow for the Admin CMS. Laravel remains intentionally outside the offline release writer boundary.

## Completed implementation batch — offline progress reconciliation (#244)

PRs [#473](https://github.com/benoyjose/JIA-Java-Interview-Academy/pull/473) through [#477](https://github.com/benoyjose/JIA-Java-Interview-Academy/pull/477) are merged across Java, Laravel, Admin, Android and iOS. The five-application batch is complete (5/5); it adds immutable event identity regression coverage, Laravel receipt conflict coverage, admin refresh-session cleanup coverage, Android academy-app queue partitioning, and serialized iOS offline queue mutations.

## Completed implementation batch — offline content and bulk CMS hardening

The five-application batch is complete (5/5, 100%). PRs #478–#482 passed their required workflows and were squash-merged on 2026-12-04.

| Application | PR | Delivered scope |
|---|---:|---|
| Java / Spring Boot | [#478](https://github.com/benoyjose/JIA-Java-Interview-Academy/pull/478) | Offline release manifest identity, slug and byte-budget guardrails |
| Laravel | [#479](https://github.com/benoyjose/JIA-Java-Interview-Academy/pull/479) | Executable Spring-first offline release boundary; no second writer |
| Admin web | [#480](https://github.com/benoyjose/JIA-Java-Interview-Academy/pull/480) | Bounded bulk publishing with per-item failure isolation |
| Android | [#481](https://github.com/benoyjose/JIA-Java-Interview-Academy/pull/481) | Atomic offline content batch activation |
| iOS | [#482](https://github.com/benoyjose/JIA-Java-Interview-Academy/pull/482) | Thread-safe offline content store operations |

## Next implementation focus

Proceed with issue [#244](https://github.com/benoyjose/JIA-Java-Interview-Academy/issues/244): durable offline progress reconciliation and conflict recovery. Decompose it into five independently testable application slices: Spring Boot receipt/reconciliation semantics; Laravel compatibility-boundary tests only where contract parity is required (Spring Boot remains the only production writer); Admin sync diagnostics; Android durable queue state and receipt handling; iOS durable queue state and receipt handling.

The next batch has not yet been opened. Do not count it as active or complete until each application has a code-bearing PR and required checks are green. The five merged PRs above leave no open implementation PR in this batch.

## Progress accounting rules

1. Count a PR as complete only after required checks pass on its latest head and it is merged.
2. Count an application slice as complete only when all five application PRs are merged.
3. Count a milestone as complete only when all issues assigned to that milestone and its acceptance criteria are closed/verified.
4. Keep repository-wide issue closure, batch completion, and milestone completion as separate metrics.
