package com.tracebox.inventory.common.exception;

/** QR token is unknown, malformed or deactivated. HTTP 400. */
public class InvalidQrCodeException extends RuntimeException {

    public InvalidQrCodeException(String message) {
        super(message);
    }
}
