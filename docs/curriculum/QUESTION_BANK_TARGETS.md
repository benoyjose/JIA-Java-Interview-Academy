# Question bank targets by difficulty

## Target

The academy question bank targets **500 questions in each difficulty band** (2,000 total):

| Difficulty | Target | Current draft baseline |
|---|---:|---:|
| BEGINNER | 500 | 20 |
| NOVICE | 500 | 20 |
| PROFESSIONAL | 500 | 0 |
| EXPERT | 500 | 0 |
| **Total** | **2,000** | **40** |

The current baseline is a count of records in the checked-in JSON draft batches. It is not a count of reviewed, approved, imported, or published questions.

## Domain allocation

The allocation is encoded in [COVERAGE_MATRIX_V1.json](COVERAGE_MATRIX_V1.json) under `targetQuestionsByDifficulty`. The coverage validator enforces:
- exactly 500 targets for each difficulty band;
- a 2,000-question total;
- per-domain difficulty totals equal each domain's `targetQuestions`;
- no positive target for a difficulty excluded from that domain.

## Authoring and release rules

- Keep imports in batches of at most 100 questions, as required by the v1 import contract.
- Use original, technically accurate prompts with plausible distractors, a correct answer, a useful explanation and hint, stable slugs, and provenance.
- Keep every new record in draft status and require technical and editorial review.
- Do not treat the target as achieved when questions are merely drafted or structurally validated.
- Track reviewed, approved, imported and published counts separately. Publication requires the editorial release gates; the import validator never publishes content.

## Current progress

The curriculum CI question-draft validator reports the checked-in draft inventory by difficulty. The target validator checks the planning allocation, not publication readiness.
