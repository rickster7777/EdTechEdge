package com.edtech.sessionservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record ReservationRequest(
        @NotBlank @Size(max = 200) String reservationRequestId,
        @NotNull UUID bookingId,
        @NotNull UUID sessionId,
        @NotNull UUID studentId) {
}
