package com.jezielcarmo.pixcharges.charge;

import com.jezielcarmo.pixcharges.charge.ChargeDtos.CreateChargeRequest;
import com.jezielcarmo.pixcharges.common.ChargeExpiredException;
import com.jezielcarmo.pixcharges.common.IdempotencyConflictException;
import com.jezielcarmo.pixcharges.common.NotFoundException;
import com.jezielcarmo.pixcharges.pix.BrCodeBuilder;
import com.jezielcarmo.pixcharges.pix.PixProperties;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

@Service
public class ChargeService {

    private final ChargeRepository repository;
    private final PixProperties pix;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate tx;
    private final Clock clock;

    public ChargeService(ChargeRepository repository, PixProperties pix, ApplicationEventPublisher events,
                         PlatformTransactionManager txManager, Clock clock) {
        this.repository = repository;
        this.pix = pix;
        this.events = events;
        this.tx = new TransactionTemplate(txManager);
        this.clock = clock;
    }

    public record CreateResult(Charge charge, boolean created) {
    }

    /**
     * Cria uma cobrança de forma idempotente. Repetir a mesma requisição com a mesma
     * Idempotency-Key devolve a cobrança original em vez de criar outra; reutilizar a
     * chave com outro corpo é rejeitado. Duas requisições simultâneas com a mesma chave
     * são resolvidas pela constraint UNIQUE do banco.
     */
    public CreateResult create(String idempotencyKey, CreateChargeRequest request) {
        String hash = requestHash(request);
        try {
            return tx.execute(status -> repository.findByIdempotencyKey(idempotencyKey)
                    .map(existing -> replay(existing, hash))
                    .orElseGet(() -> new CreateResult(repository.saveAndFlush(newCharge(idempotencyKey, hash, request)), true)));
        } catch (DataIntegrityViolationException raceLost) {
            Charge existing = repository.findByIdempotencyKey(idempotencyKey).orElseThrow(() -> raceLost);
            return replay(existing, hash);
        }
    }

    @Transactional(readOnly = true)
    public Charge get(UUID id) {
        return repository.findById(id).orElseThrow(() -> new NotFoundException("Cobrança " + id + " não existe"));
    }

    /**
     * Simula a confirmação de pagamento pelo PSP. Se chegar depois do vencimento,
     * a cobrança é expirada (e isso é salvo) e o pagamento é recusado.
     */
    @Transactional(noRollbackFor = ChargeExpiredException.class)
    public Charge pay(UUID id) {
        Charge charge = get(id);
        Instant now = clock.instant();
        if (charge.getStatus() == ChargeStatus.PENDING && charge.isPastExpiration(now)) {
            charge.expire();
            events.publishEvent(ChargeStatusChangedEvent.of(charge, now));
            throw new ChargeExpiredException("Cobrança expirou em " + charge.getExpiresAt());
        }
        charge.markPaid(now);
        events.publishEvent(ChargeStatusChangedEvent.of(charge, now));
        return charge;
    }

    @Transactional
    public Charge cancel(UUID id) {
        Charge charge = get(id);
        charge.cancel();
        events.publishEvent(ChargeStatusChangedEvent.of(charge, clock.instant()));
        return charge;
    }

    /** Expira em lotes as cobranças pendentes vencidas. Retorna quantas foram expiradas. */
    @Transactional
    public int expireOverdue(int batchSize) {
        Instant now = clock.instant();
        List<Charge> overdue = repository.findByStatusAndExpiresAtLessThanEqual(
                ChargeStatus.PENDING, now, PageRequest.of(0, batchSize));
        for (Charge charge : overdue) {
            charge.expire();
            events.publishEvent(ChargeStatusChangedEvent.of(charge, now));
        }
        return overdue.size();
    }

    private Charge newCharge(String idempotencyKey, String hash, CreateChargeRequest request) {
        UUID id = UUID.randomUUID();
        String txid = id.toString().replace("-", "");
        Instant now = clock.instant();
        Duration ttl = request.expiresInSeconds() != null
                ? Duration.ofSeconds(request.expiresInSeconds())
                : pix.defaultExpiration();
        BigDecimal amount = request.amount().setScale(2, RoundingMode.HALF_UP);

        String brCode = BrCodeBuilder.builder()
                .pixKey(pix.key())
                .merchantName(pix.merchantName())
                .merchantCity(pix.merchantCity())
                .amount(amount)
                .description(request.description())
                .txid(txid)
                .build();

        return new Charge(id, txid, amount, request.description(), brCode, idempotencyKey, hash, now, now.plus(ttl));
    }

    private static CreateResult replay(Charge existing, String hash) {
        if (!existing.getRequestHash().equals(hash)) {
            throw new IdempotencyConflictException(
                    "Esta Idempotency-Key já foi usada com outro corpo de requisição");
        }
        return new CreateResult(existing, false);
    }

    static String requestHash(CreateChargeRequest r) {
        String canonical = r.amount().setScale(2, RoundingMode.HALF_UP).toPlainString()
                + "|" + (r.description() == null ? "" : r.description())
                + "|" + (r.expiresInSeconds() == null ? "" : r.expiresInSeconds());
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
