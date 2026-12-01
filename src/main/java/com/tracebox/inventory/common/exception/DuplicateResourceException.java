package com.tracebox.inventory.common.exception;

/** A unique value (email, SKU, ...) already exists. HTTP 409. */
public class DuplicateResourceException extends RuntimeException {

    public DuplicateResourceException(String message) {
        super(message);
    }
}
