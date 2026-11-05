package com.edtech.sessionservice.messaging;

import com.edtech.sessionservice.domain.SessionStatus;
import com.edtech.sessionservice.domain.SessionType;
import java.time.Instant;
import java.util.UUID;

public record SessionInventoryEvent(
        UUID eventId,
        int schemaVersion,
        UUID sessionId,
        long sessionVersion,
        UUID teacherId,
        String title,
        String description,
        SessionType sessionType,
        int capacity,
        Instant startAt,
        Instant endAt,
        String timeZone,
        SessionStatus status,
        Instant occurredAt
) {
}