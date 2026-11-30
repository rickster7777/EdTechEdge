package com.edtech.bookingservice.messaging;

import java.time.Instant;
import java.util.UUID;

public record BookingEvent(
        UUID eventId,
        String eventType,
        UUID bookingId,
        UUID studentId,
        UUID teacherId,
        UUID sessionId,
        Instant occurredAt) {
}
