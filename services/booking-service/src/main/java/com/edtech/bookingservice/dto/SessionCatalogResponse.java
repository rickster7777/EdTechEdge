package com.edtech.bookingservice.dto;

import java.time.Instant;
import java.util.UUID;

public record SessionCatalogResponse(
        UUID id,
        UUID teacherId,
        String title,
        String description,
        String sessionType,
        int capacity,
        int availableSeats,
        Instant startAt,
        Instant endAt,
        String timeZone,
        String status,
        Instant createdAt,
        Instant updatedAt) {
}
