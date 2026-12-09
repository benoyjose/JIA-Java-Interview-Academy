CREATE TABLE learner_push_notification_outbox (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    device_token_id UUID NOT NULL REFERENCES learner_device_push_tokens(id) ON DELETE CASCADE,
    dedupe_key VARCHAR(180) NOT NULL,
    notification_type VARCHAR(40) NOT NULL,
    title VARCHAR(120) NOT NULL,
    body VARCHAR(240) NOT NULL,
    payload JSONB NOT NULL DEFAULT '{}'::jsonb,
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING', 'SENDING', 'DELIVERED', 'FAILED', 'CANCELLED')),
    attempts INTEGER NOT NULL DEFAULT 0 CHECK (attempts >= 0),
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    lease_expires_at TIMESTAMPTZ,
    provider_message_id VARCHAR(180),
    last_error_code VARCHAR(80),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    delivered_at TIMESTAMPTZ,
    CONSTRAINT uq_learner_push_outbox_dedupe UNIQUE (user_id, device_token_id, dedupe_key)
);

CREATE INDEX idx_learner_push_outbox_pending
    ON learner_push_notification_outbox (next_attempt_at, created_at)
    WHERE status = 'PENDING';

CREATE INDEX idx_learner_push_outbox_expired_lease
    ON learner_push_notification_outbox (lease_expires_at)
    WHERE status = 'SENDING';

CREATE INDEX idx_learner_push_outbox_user_created
    ON learner_push_notification_outbox (user_id, created_at DESC);
