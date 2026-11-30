package com.edtech.sessionservice.dto;

import com.edtech.sessionservice.domain.SessionStatus;
import com.edtech.sessionservice.domain.SessionType;
import java.time.Instant;
import java.util.UUID;

public record SessionResponse(
        UUID id,
        UUID teacherId,
        String title,
        String description,
        SessionType sessionType,
        int capacity,
        int availableSeats,
        Instant startAt,
        Instant endAt,
        String timeZone,
        SessionStatus status,
        Instant createdAt,
        Instant updatedAt
) {
}
