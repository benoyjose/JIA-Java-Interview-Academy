# Learning goal reminder delivery

Reminder preferences are learner-owned and opt-in. The API stores timezone, daily reminder time, quiet hours, and daily/weekly study targets. Android and iOS register provider tokens through the authenticated device-token lifecycle; raw tokens are never returned to clients.

## Delivery architecture

- A scheduled Spring Boot worker runs only when `JIA_PUSH_ENABLED=true`.
- Configure `JIA_PUSH_ENDPOINT` as an HTTPS provider gateway and `JIA_PUSH_TOKEN` as a secret outside source control. The gateway contract accepts token, platform, title, body and a safe deep link, and must honor the `Idempotency-Key` header.
- Due reminders are evaluated in each learner's IANA timezone. Quiet-hours boundaries use the DST-aware scheduling policy.
- A learner with progress activity since local midnight receives no stale daily reminder.
- An outbox uniqueness constraint deduplicates each local-day/device reminder. Claims have a two-minute lease; expired claims recover to pending and attempts are bounded.
- Provider 404/410 responses retire invalid device tokens. Transient responses use bounded exponential backoff; permanent failures are retained for diagnosis using sanitized error codes.
- Notification content is generic and contains no answers, private progress details, credentials or other sensitive learner data.
- Delivery is disabled by default. Do not enable it until the HTTPS provider endpoint is configured, its idempotency behavior is verified, and platform permission UX is released.

## Operational acceptance

Verify opt-in/opt-out, token rotation and logout revocation; timezone and DST boundaries; quiet hours; stale-progress suppression; duplicate scheduler execution; provider timeout/429/5xx; invalid-token retirement; process death and lease recovery; and delivery exhaustion. The generic HTTP adapter is a provider integration boundary, not evidence that FCM/APNs credentials or production delivery have been provisioned.
