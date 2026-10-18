package com.edtech.sessionservice.exception;

public class SessionAccessDeniedException extends RuntimeException {

    public SessionAccessDeniedException() {
        super("Only the owning teacher may perform this operation");
    }
}
