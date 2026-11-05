package com.edtech.bookingservice.messaging;

import com.edtech.bookingservice.domain.SessionType;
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
        SourceSessionStatus status,
        Instant occurredAt
) {
    public enum SourceSessionStatus {
        DRAFT,
        PUBLISHED,
        CANCELLED
    }
}