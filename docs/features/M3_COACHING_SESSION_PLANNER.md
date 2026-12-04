# CoachingSessionPlanner

M3 implementation contract.

- Deterministic, side-effect-free domain logic.
- Reject invalid identity and impossible inputs at the boundary.
- Keep learner scope explicit; deduplicate replayed event identifiers where applicable.
- Expose stable output suitable for API adapters and client parity.

The module is intentionally isolated from persistence and transport so adapters can integrate it without coupling business rules to HTTP or database concerns.
