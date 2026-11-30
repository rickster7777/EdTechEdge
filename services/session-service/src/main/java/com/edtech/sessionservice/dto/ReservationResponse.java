package com.edtech.sessionservice.dto;

import com.edtech.sessionservice.domain.ReservationStatus;
import java.time.Instant;
import java.util.UUID;

public record ReservationResponse(
        UUID reservationId,
        String reservationRequestId,
        UUID bookingId,
        UUID sessionId,
        UUID studentId,
        ReservationStatus status,
        Instant expiresAt) {
}
