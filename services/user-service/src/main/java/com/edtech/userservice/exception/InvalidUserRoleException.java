package com.edtech.userservice.exception;

public class InvalidUserRoleException extends RuntimeException {
    public InvalidUserRoleException() {
        super("Only STUDENT and TEACHER profiles can be created through this endpoint");
    }
}
