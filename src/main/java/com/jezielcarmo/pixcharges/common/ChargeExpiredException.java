package com.jezielcarmo.pixcharges.common;

/** Pagamento recebido depois do vencimento: a cobrança é marcada como expirada e o pagamento recusado. */
public class ChargeExpiredException extends RuntimeException {
    public ChargeExpiredException(String message) {
        super(message);
    }
}
