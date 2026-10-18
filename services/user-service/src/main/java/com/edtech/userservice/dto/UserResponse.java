package com.edtech.userservice.dto;

import com.edtech.userservice.domain.UserRole;
import com.edtech.userservice.domain.UserStatus;
import java.time.Instant;
import java.util.UUID;

public record UserResponse(
        UUID id,
        String email,
        String fullName,
        String phoneNumber,
        UserRole role,
        UserStatus status,
        UUID instituteId,
        Instant createdAt,
        Instant updatedAt
) {
}
