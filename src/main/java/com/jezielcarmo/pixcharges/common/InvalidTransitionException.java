package com.jezielcarmo.pixcharges.common;

/** Tentativa de mudar uma cobrança para um estado que a máquina de estados não permite. */
public class InvalidTransitionException extends RuntimeException {
    public InvalidTransitionException(String message) {
        super(message);
    }
}
