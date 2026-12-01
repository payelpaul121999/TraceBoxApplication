package com.tracebox.inventory.common.exception;

/** An operation would make inventory negative. HTTP 409. */
public class InsufficientStockException extends RuntimeException {

    public InsufficientStockException(String message) {
        super(message);
    }
}
