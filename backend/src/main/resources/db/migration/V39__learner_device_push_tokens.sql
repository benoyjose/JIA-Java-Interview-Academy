CREATE TABLE learner_device_push_tokens (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    platform VARCHAR(16) NOT NULL CHECK (platform IN ('ANDROID', 'IOS')),
    token_hash CHAR(64) NOT NULL UNIQUE,
    token_value VARCHAR(4096) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT true,
    last_seen_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX learner_device_push_tokens_active_user_idx
    ON learner_device_push_tokens (user_id, platform, last_seen_at DESC)
    WHERE active = true;
