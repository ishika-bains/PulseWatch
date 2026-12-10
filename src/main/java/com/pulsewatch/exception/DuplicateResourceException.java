package com.pulsewatch.exception;

/**
 * Exception thrown when attempting to create or update a resource that conflicts with an existing one.
 */
public class DuplicateResourceException extends RuntimeException {

    public DuplicateResourceException(String message) {
        super(message);
    }
}
