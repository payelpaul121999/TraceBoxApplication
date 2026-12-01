package com.tracebox.inventory.common.exception;

/** Thrown for semantically invalid requests (bad sort field, bad state transition, ...). Mapped to HTTP 400. */
public class InvalidRequestException extends RuntimeException {

    public InvalidRequestException(String message) {
        super(message);
    }
}
