package com.edtech.userservice.dto;

import com.edtech.userservice.domain.UserRole;
import com.edtech.userservice.domain.UserStatus;
import java.util.UUID;

public record UpdateUserRequest(
        String fullName,
        String phoneNumber,
        UserRole role,
        UserStatus status,
        UUID instituteId
) {
}
