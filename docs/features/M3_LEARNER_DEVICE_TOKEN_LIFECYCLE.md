# Learner device-token lifecycle — issue #222

- `POST /api/v1/me/device-tokens` registers or refreshes an Android/iOS token for the authenticated learner.
- `DELETE /api/v1/me/device-tokens/{tokenId}` revokes one token only when owned by the authenticated learner.
- `DELETE /api/v1/me/device-tokens` revokes all tokens for logout/account removal.
- The API returns only an internal row ID, platform and active state; it never returns the provider token.
- SHA-256 digest uniqueness supports token rotation and safe account reassignment. Raw provider tokens must never be logged.
- Account deletion cascades token removal.

This is only the token registry portion of #222. Provider delivery, idempotent outbox, scheduler, DST/quiet-hours integration, opt-out suppression, Android permission/channel UX and iOS parity are still required. Do not close #222 on this change alone.
