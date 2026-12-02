-- Retain the latest bookmark event tuple, including unbookmarked tombstones.
-- The tuple makes retries and out-of-order offline delivery deterministic.
CREATE TABLE learner_bookmark_projection (
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    lesson_id UUID NOT NULL REFERENCES lessons(id) ON DELETE CASCADE,
    is_bookmarked BOOLEAN NOT NULL,
    projection_event_at TIMESTAMPTZ NOT NULL,
    projection_event_id UUID NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, lesson_id)
);

CREATE INDEX idx_learner_bookmark_projection_user_updated
    ON learner_bookmark_projection(user_id, updated_at DESC);
