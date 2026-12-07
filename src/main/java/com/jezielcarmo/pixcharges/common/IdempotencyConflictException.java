package com.jezielcarmo.pixcharges.common;

/** A mesma Idempotency-Key foi reutilizada com um corpo diferente do original. */
public class IdempotencyConflictException extends RuntimeException {
    public IdempotencyConflictException(String message) {
        super(message);
    }
}
