package com.jezielcarmo.pixcharges.charge;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public final class ChargeDtos {

    private ChargeDtos() {
    }

    public record CreateChargeRequest(
            @NotNull @DecimalMin("0.01") @DecimalMax("999999.99") @Digits(integer = 6, fraction = 2)
            BigDecimal amount,
            @Size(max = 72)
            String description,
            @Min(60) @Max(86400)
            Integer expiresInSeconds
    ) {
    }

    public record ChargeResponse(
            UUID id,
            String txid,
            BigDecimal amount,
            String description,
            ChargeStatus status,
            String pixCopyPaste,
            String qrCodeUrl,
            Instant createdAt,
            Instant expiresAt,
            Instant paidAt
    ) {
        static ChargeResponse from(Charge c) {
            return new ChargeResponse(c.getId(), c.getTxid(), c.getAmount(), c.getDescription(), c.getStatus(),
                    c.getPixCopyPaste(), "/charges/" + c.getId() + "/qrcode",
                    c.getCreatedAt(), c.getExpiresAt(), c.getPaidAt());
        }
    }
}
