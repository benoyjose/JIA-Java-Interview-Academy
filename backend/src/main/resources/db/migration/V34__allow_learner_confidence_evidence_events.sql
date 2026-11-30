-- Keep the immutable progress ledger event constraint aligned with the v1 API.
-- Confidence is first-party evidence, not a client-supplied mastery score.
ALTER TABLE learner_progress_events
    DROP CONSTRAINT chk_progress_event_type;

ALTER TABLE learner_progress_events
    ADD CONSTRAINT chk_progress_event_type CHECK (
        event_type IN (
            'LESSON_STARTED',
            'LESSON_COMPLETED',
            'QUESTION_ANSWERED',
            'QUIZ_SUBMITTED',
            'BOOKMARK_CHANGED',
            'REVIEW_COMPLETED',
            'CONFIDENCE_RECORDED'
        )
    );
