package com.tracebox.inventory.common.exception;

/** The stock request is no longer PENDING (already approved or rejected). HTTP 409. */
public class RequestAlreadyProcessedException extends RuntimeException {

    public RequestAlreadyProcessedException(String message) {
        super(message);
    }
}
