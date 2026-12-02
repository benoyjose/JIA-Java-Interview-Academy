# Learning commitment progress

Spring Boot is the canonical production writer for daily commitments and session receipts. Laravel mirrors the API for compatibility only.

- Goals are 5–240 minutes per day; a saved daily plan goal of zero disables the plan cap and leaves the commitment tracker at its conservative 30-minute default.
- Session requests require a client-generated UUID. The append-only session ledger makes retries idempotent across network failures, process restarts and duplicate submissions.
- Daily totals are persisted by learner and learner-local calendar date. Local dates use an IANA timezone, including daylight-saving transitions.
- Weekly targets count distinct completed local days from Monday through the current local date.
- A missed or unfinished current day does not erase the previous completed-day streak before the current local day ends.
- Goal progression is a recommendation only. It never silently changes a learner's saved target and is based on at most seven recorded local days.
- Session minutes are bounded, daily totals are capped at 1,440 minutes, and learner identity is always taken from the authenticated session.
