package com.edtech.userservice.dto;

public record UpdateUserRequest(
        String fullName,
        String phoneNumber,
        String profileImage
) {
}
