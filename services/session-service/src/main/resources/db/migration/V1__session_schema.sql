CREATE TABLE sessions (
    id UUID PRIMARY KEY,
    teacher_id UUID NOT NULL,
    title VARCHAR(200) NOT NULL,
    description VARCHAR(2000),
    session_type VARCHAR(20) NOT NULL,
    capacity INTEGER NOT NULL,
    start_at TIMESTAMP WITH TIME ZONE NOT NULL,
    end_at TIMESTAMP WITH TIME ZONE NOT NULL,
    time_zone VARCHAR(100) NOT NULL,
    status VARCHAR(20) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_sessions_teacher_start ON sessions (teacher_id, start_at);
CREATE INDEX idx_sessions_status_start ON sessions (status, start_at);

CREATE TABLE teacher_schedule_locks (
    teacher_id UUID PRIMARY KEY
);