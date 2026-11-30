ALTER TABLE sessions ADD COLUMN available_seats INTEGER NOT NULL DEFAULT 0;
UPDATE sessions SET available_seats = capacity;
ALTER TABLE sessions
    ADD CONSTRAINT ck_sessions_available_seats
    CHECK (available_seats >= 0 AND available_seats <= capacity);

CREATE TABLE seat_reservations (
    id UUID PRIMARY KEY,
    reservation_request_id VARCHAR(200) NOT NULL UNIQUE,
    booking_id UUID NOT NULL,
    session_id UUID NOT NULL REFERENCES sessions(id),
    student_id UUID NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('HELD', 'CONFIRMED', 'EXPIRED', 'RELEASED')),
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE INDEX idx_seat_reservations_expiry
    ON seat_reservations (status, expires_at);
CREATE INDEX idx_seat_reservations_session_status
    ON seat_reservations (session_id, status);

CREATE TABLE reservation_outbox_events (
    id UUID PRIMARY KEY,
    reservation_id UUID NOT NULL REFERENCES seat_reservations(id),
    session_id UUID NOT NULL REFERENCES sessions(id),
    event_type VARCHAR(50) NOT NULL,
    payload VARCHAR(10000) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    published_at TIMESTAMP WITH TIME ZONE,
    attempts INTEGER NOT NULL DEFAULT 0,
    last_error VARCHAR(1000)
);

CREATE INDEX idx_reservation_outbox_pending
    ON reservation_outbox_events (published_at, created_at);
