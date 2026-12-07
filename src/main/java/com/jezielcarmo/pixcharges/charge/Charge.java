package com.jezielcarmo.pixcharges.charge;

import com.jezielcarmo.pixcharges.common.InvalidTransitionException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "charges")
public class Charge {

    @Id
    private UUID id;

    @Column(nullable = false, unique = true, length = 35)
    private String txid;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(length = 72)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ChargeStatus status;

    @Column(name = "pix_copy_paste", nullable = false, columnDefinition = "text")
    private String pixCopyPaste;

    @Column(name = "idempotency_key", nullable = false, unique = true, length = 64)
    private String idempotencyKey;

    @Column(name = "request_hash", nullable = false, length = 64)
    private String requestHash;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "paid_at")
    private Instant paidAt;

    /** Controle otimista: duas confirmações simultâneas não pagam a mesma cobrança duas vezes. */
    @Version
    private Long version;

    protected Charge() {
    }

    public Charge(UUID id, String txid, BigDecimal amount, String description, String pixCopyPaste,
                  String idempotencyKey, String requestHash, Instant createdAt, Instant expiresAt) {
        this.id = id;
        this.txid = txid;
        this.amount = amount;
        this.description = description;
        this.pixCopyPaste = pixCopyPaste;
        this.idempotencyKey = idempotencyKey;
        this.requestHash = requestHash;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
        this.status = ChargeStatus.PENDING;
    }

    public void markPaid(Instant now) {
        transitionTo(ChargeStatus.PAID);
        this.paidAt = now;
    }

    public void cancel() {
        transitionTo(ChargeStatus.CANCELLED);
    }

    public void expire() {
        transitionTo(ChargeStatus.EXPIRED);
    }

    public boolean isPastExpiration(Instant now) {
        return !now.isBefore(expiresAt);
    }

    private void transitionTo(ChargeStatus next) {
        if (!status.canTransitionTo(next)) {
            throw new InvalidTransitionException("Não é possível ir de " + status + " para " + next);
        }
        this.status = next;
    }

    public UUID getId() { return id; }
    public String getTxid() { return txid; }
    public BigDecimal getAmount() { return amount; }
    public String getDescription() { return description; }
    public ChargeStatus getStatus() { return status; }
    public String getPixCopyPaste() { return pixCopyPaste; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getRequestHash() { return requestHash; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getPaidAt() { return paidAt; }
}
