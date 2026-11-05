CREATE TABLE bookable_sessions (
    id UUID PRIMARY KEY,
    teacher_id UUID NOT NULL,
    title VARCHAR(200) NOT NULL,
    description VARCHAR(2000),
    session_type VARCHAR(20) NOT NULL CHECK (session_type IN ('ONE_TO_ONE', 'GROUP')),
    max_capacity INTEGER NOT NULL CHECK (max_capacity > 0 AND max_capacity <= 5),
    booked_count INTEGER NOT NULL DEFAULT 0 CHECK (booked_count >= 0 AND booked_count <= max_capacity),
    start_at TIMESTAMP WITH TIME ZONE NOT NULL,
    end_at TIMESTAMP WITH TIME ZONE NOT NULL,
    time_zone VARCHAR(100) NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('DRAFT', 'PUBLISHED', 'CLOSED', 'CANCELLED')),
    source_version BIGINT NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CHECK (end_at > start_at),
    CHECK (session_type <> 'ONE_TO_ONE' OR max_capacity = 1)
);

CREATE INDEX idx_bookable_sessions_status_start ON bookable_sessions (status, start_at);

CREATE TABLE bookings (
    id UUID PRIMARY KEY,
    session_id UUID NOT NULL REFERENCES bookable_sessions(id),
    student_id UUID NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('CONFIRMED', 'CANCELLED')),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_booking_session_student UNIQUE (session_id, student_id)
);

CREATE INDEX idx_bookings_student_created ON bookings (student_id, created_at DESC);

CREATE TABLE idempotency_records (
    id UUID PRIMARY KEY,
    caller_id UUID NOT NULL,
    idempotency_key VARCHAR(200) NOT NULL,
    request_hash VARCHAR(64) NOT NULL,
    response_status INTEGER NOT NULL,
    response_body VARCHAR(4000) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_idempotency_caller_key UNIQUE (caller_id, idempotency_key)
);