package com.edtech.bookingservice.dto;

import java.util.UUID;

public record ReservationRequest(String reservationRequestId, UUID bookingId, UUID sessionId, UUID studentId) {
}
