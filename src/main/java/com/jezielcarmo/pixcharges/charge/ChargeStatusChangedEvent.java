package com.jezielcarmo.pixcharges.charge;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Publicado sempre que uma cobrança muda de estado; vira o corpo do webhook. */
public record ChargeStatusChangedEvent(
        UUID chargeId,
        String txid,
        BigDecimal amount,
        ChargeStatus status,
        Instant occurredAt
) {
    static ChargeStatusChangedEvent of(Charge charge, Instant now) {
        return new ChargeStatusChangedEvent(charge.getId(), charge.getTxid(), charge.getAmount(),
                charge.getStatus(), now);
    }
}
