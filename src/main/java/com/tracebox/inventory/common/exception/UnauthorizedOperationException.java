package com.tracebox.inventory.common.exception;

/** Authenticated but not allowed to perform this operation. HTTP 403. */
public class UnauthorizedOperationException extends RuntimeException {

    public UnauthorizedOperationException(String message) {
        super(message);
    }
}
