package com.edtech.bookingservice.domain;

import java.util.UUID;

public record BookingWorkflowStart(BookingResult result, UUID bookingId, boolean continueWorkflow) {
}
