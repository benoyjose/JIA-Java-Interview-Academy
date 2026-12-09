# Learner device-token lifecycle — issue #222

## API

- `POST /api/v1/me/device-tokens`: register or refresh the authenticated learner's Android/iOS provider token.
- `DELETE /api/v1/me/device-tokens/{tokenId}`: revoke one token owned by the authenticated learner.
- `DELETE /api/v1/me/device-tokens`: revoke all tokens owned by the authenticated learner (logout/account-removal hook).

The API accepts `platform` and `token`. It returns only the internal token-row ID, platform and active state. It never returns the provider token. The database stores a SHA-256 lookup digest and the provider token required by the delivery adapter. The digest is not an authentication credential.

## Ownership and rotation

- All operations require an authenticated `CurrentUser`.
- A token is globally unique by digest. Registering the same provider token after account switching transfers ownership to the currently authenticated account and reactivates it.
- Revocation is owner-scoped; an ID belonging to another learner is a no-op.
- Token rotation is represented by registering the new token and revoking the old row. Provider invalid-token responses must deactivate the matching row.
- The app must call revoke-all on logout where the platform lifecycle permits it, and must re-register after login/token refresh.

## Security and privacy

- Do not log provider token values or include them in API responses, analytics, notification payloads or audit metadata.
- Enforce TLS at the ingress and authenticated rate limits on registration endpoints.
- Delete tokens through the user foreign-key cascade when an account is deleted.
- Notifications must contain no answers, credentials or private progress detail.

## Remaining #222 delivery acceptance

This PR implements registration, ownership transfer, and revocation. It does not claim provider delivery is live. A provider adapter, idempotent delivery ledger/outbox, scheduler, quiet-hours/DST integration tests and Android notification permission/channel integration remain required before closing #222.
