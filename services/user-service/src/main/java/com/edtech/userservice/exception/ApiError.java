package com.edtech.userservice.exception;

import java.time.Instant;

public record ApiError(String message, Instant timestamp) {
}
