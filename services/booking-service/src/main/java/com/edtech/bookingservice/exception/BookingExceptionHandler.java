package com.edtech.bookingservice.exception;

import com.edtech.bookingservice.dto.ApiError;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClientException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class BookingExceptionHandler {

    @ExceptionHandler(BookingNotFoundException.class)
    public ResponseEntity<ApiError> handleNotFound(BookingNotFoundException exception) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ApiError("NOT_FOUND", exception.getMessage(), Instant.now()));
    }

    @ExceptionHandler(BookingConflictException.class)
    public ResponseEntity<ApiError> handleConflict(BookingConflictException exception) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ApiError("BOOKING_CONFLICT", exception.getMessage(), Instant.now()));
    }

    @ExceptionHandler(BookingDependencyException.class)
    public ResponseEntity<ApiError> handleDependencyUnavailable(BookingDependencyException exception) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(new ApiError("DEPENDENCY_UNAVAILABLE", exception.getMessage(), Instant.now()));
    }

    @ExceptionHandler(RestClientException.class)
    public ResponseEntity<ApiError> handleRemoteServiceFailure(RestClientException exception) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(new ApiError("DEPENDENCY_UNAVAILABLE",
                        "A required service is temporarily unavailable", Instant.now()));
    }
}