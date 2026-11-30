package com.edtech.sessionservice.messaging;

import com.edtech.sessionservice.domain.ReservationStatus;
import java.time.Instant;
import java.util.UUID;

public record ReservationEvent(
        UUID eventId,
        String eventType,
        UUID reservationId,
        String reservationRequestId,
        UUID bookingId,
        UUID sessionId,
        UUID studentId,
        ReservationStatus status,
        Instant expiresAt,
        Instant occurredAt) {
}
