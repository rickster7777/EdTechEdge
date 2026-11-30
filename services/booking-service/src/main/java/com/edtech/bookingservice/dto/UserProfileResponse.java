package com.edtech.bookingservice.dto;

import java.util.UUID;

public record UserProfileResponse(UUID id, String userType, String status) {
}
