package com.edtech.bookingservice.dto;

import java.time.Instant;
import java.util.UUID;

public record ReservationResponse(
        UUID reservationId,
        String reservationRequestId,
        UUID bookingId,
        UUID sessionId,
        UUID studentId,
        String status,
        Instant expiresAt) {
}
