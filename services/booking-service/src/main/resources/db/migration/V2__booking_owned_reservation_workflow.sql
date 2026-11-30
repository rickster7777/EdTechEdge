DROP TABLE idempotency_records;
DROP TABLE bookings;
DROP TABLE bookable_sessions;

CREATE TABLE bookings (
    id UUID PRIMARY KEY,
    session_id UUID NOT NULL,
    student_id UUID NOT NULL,
    teacher_id UUID,
    reservation_id UUID,
    reservation_request_id VARCHAR(200) NOT NULL UNIQUE,
    expires_at TIMESTAMP WITH TIME ZONE,
    status VARCHAR(20) NOT NULL CHECK (status IN ('PENDING', 'CONFIRMED', 'CANCELLED', 'EXPIRED')),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE INDEX idx_bookings_student_status ON bookings (student_id, status);
CREATE INDEX idx_bookings_session_student_status ON bookings (session_id, student_id, status);
CREATE INDEX idx_bookings_pending_created ON bookings (status, created_at);

CREATE TABLE idempotency_records (
    id UUID PRIMARY KEY,
    caller_id UUID NOT NULL,
    idempotency_key VARCHAR(200) NOT NULL,
    request_hash VARCHAR(64) NOT NULL,
    booking_id UUID REFERENCES bookings(id),
    response_status INTEGER NOT NULL,
    response_body VARCHAR(4000) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_idempotency_caller_key UNIQUE (caller_id, idempotency_key)
);

CREATE TABLE student_booking_locks (
    student_id UUID PRIMARY KEY
);

CREATE TABLE booking_outbox_events (
    id UUID PRIMARY KEY,
    booking_id UUID NOT NULL REFERENCES bookings(id),
    event_type VARCHAR(50) NOT NULL,
    payload VARCHAR(10000) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    published_at TIMESTAMP WITH TIME ZONE,
    attempts INTEGER NOT NULL DEFAULT 0,
    last_error VARCHAR(1000)
);

CREATE INDEX idx_booking_outbox_pending ON booking_outbox_events (published_at, created_at);
