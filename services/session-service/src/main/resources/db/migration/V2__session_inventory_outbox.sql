ALTER TABLE sessions ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

CREATE TABLE session_outbox_events (
    id UUID PRIMARY KEY,
    session_id UUID NOT NULL REFERENCES sessions(id),
    session_version BIGINT NOT NULL,
    payload VARCHAR(10000) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    published_at TIMESTAMP WITH TIME ZONE,
    attempts INTEGER NOT NULL DEFAULT 0,
    last_error VARCHAR(1000),
    CONSTRAINT uk_session_outbox_session_version UNIQUE (session_id, session_version)
);

CREATE INDEX idx_session_outbox_pending ON session_outbox_events (published_at, created_at);