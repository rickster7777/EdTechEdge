package com.edtech.bookingservice.exception;

public class BookingDependencyException extends RuntimeException {

    public BookingDependencyException(String message, Throwable cause) {
        super(message, cause);
    }
}
