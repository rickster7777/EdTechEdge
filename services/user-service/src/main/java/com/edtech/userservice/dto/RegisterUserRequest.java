package com.edtech.userservice.dto;

import com.edtech.userservice.domain.UserRole;
import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record RegisterUserRequest(
        @NotBlank(message = "Email is required")
        @Email(message = "Email must be valid")
        String email,

        @NotBlank(message = "Full name is required")
        String fullName,

        String phoneNumber,

        @JsonProperty("userType")
        @JsonAlias("role")
        @NotNull(message = "User type is required")
        UserRole role,

        @Size(max = 2048)
        String profileImage
) {
    public RegisterUserRequest {
        if (email != null) {
            email = email.trim();
        }
    }
}

/*
Request DTO = What we accept.
Entity = What we store.
Response DTO = What we reveal.
*/