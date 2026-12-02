# Learner commitment and streak API

- Spring Boot is the canonical production writer; Laravel provides the compatibility implementation.
- The shared schema persists per-learner local-date goals, completed minutes, timezone and completed-session count.
- Authenticated GET/POST endpoints derive identity only from the existing JIA token middleware; clients never submit a user ID.
- Timezones are validated and local dates/week boundaries are calculated with Carbon.
- Session UUIDs are stored in a separate unique ledger. Replaying a session ID never adds minutes twice.
- Weekly progress counts distinct completed local days from Monday through the current local date.
- An unfinished current day preserves yesterday's streak until the learner's local day ends.
- Goal progression is advisory only and never silently mutates the learner's saved target.

Remaining hardening: define a privacy retention period for the session ledger and ensure operational deletion/export workflows include those rows.
