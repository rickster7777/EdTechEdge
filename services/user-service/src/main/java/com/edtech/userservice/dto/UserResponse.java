package com.edtech.userservice.dto;

import com.edtech.userservice.domain.UserRole;
import com.edtech.userservice.domain.UserStatus;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;
import java.util.UUID;

public record UserResponse(
        UUID id,
        String email,
        String fullName,
        String phoneNumber,
        String profileImage,
        @JsonProperty("userType") UserRole role,
        UserStatus status,
        Instant createdAt,
        Instant updatedAt
) {
}
