package com.jezielcarmo.pixcharges.charge;

import java.util.EnumSet;
import java.util.Set;

/**
 * Ciclo de vida de uma cobrança. Só PENDING aceita transições;
 * PAID, EXPIRED e CANCELLED são estados finais.
 */
public enum ChargeStatus {
    PENDING,
    PAID,
    EXPIRED,
    CANCELLED;

    private Set<ChargeStatus> allowedNext() {
        return this == PENDING ? EnumSet.of(PAID, EXPIRED, CANCELLED) : EnumSet.noneOf(ChargeStatus.class);
    }

    public boolean canTransitionTo(ChargeStatus next) {
        return allowedNext().contains(next);
    }

    public boolean isFinal() {
        return allowedNext().isEmpty();
    }
}
