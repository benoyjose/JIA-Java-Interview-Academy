CREATE TABLE learner_daily_commitments (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    local_date DATE NOT NULL,
    timezone VARCHAR(64) NOT NULL,
    goal_minutes SMALLINT NOT NULL DEFAULT 30 CHECK (goal_minutes BETWEEN 5 AND 240),
    completed_minutes INTEGER NOT NULL DEFAULT 0 CHECK (completed_minutes BETWEEN 0 AND 1440),
    sessions_completed INTEGER NOT NULL DEFAULT 0 CHECK (sessions_completed >= 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT learner_daily_commitment_user_date_unique UNIQUE (user_id, local_date)
);

CREATE INDEX idx_learner_daily_commitments_user_date
    ON learner_daily_commitments(user_id, local_date DESC);

-- Session IDs are globally unique so replaying the same client request cannot
-- add minutes twice, even after process death or a network timeout.
CREATE TABLE learner_commitment_sessions (
    session_id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    local_date DATE NOT NULL,
    minutes SMALLINT NOT NULL CHECK (minutes BETWEEN 1 AND 240),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_learner_commitment_sessions_user_date
    ON learner_commitment_sessions(user_id, local_date);
