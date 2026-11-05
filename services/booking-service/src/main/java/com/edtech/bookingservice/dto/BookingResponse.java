package com.edtech.bookingservice.dto;

import com.edtech.bookingservice.domain.BookingStatus;
import java.time.Instant;
import java.util.UUID;

public record BookingResponse(UUID id, UUID sessionId, UUID studentId, BookingStatus status,
                              Instant createdAt, Instant updatedAt) {
}