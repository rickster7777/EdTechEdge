package com.edtech.userservice.dto;

import com.edtech.userservice.domain.UserRole;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record RegisterUserRequest(
        @NotBlank(message = "Email is required")
        @Email(message = "Email must be valid")
        String email,

        @NotBlank(message = "Password is required")
        @Size(min = 8, message = "Password must be at least 8 characters")
        String password,

        @NotBlank(message = "Full name is required")
        String fullName,

        String phoneNumber,

        @NotNull(message = "Role is required")
        UserRole role,

        UUID instituteId
) {
}

/*
Request DTO = What we accept.
Entity = What we store.
Response DTO = What we reveal.
*/