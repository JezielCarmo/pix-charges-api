package com.jezielcarmo.pixcharges.webhook;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jezielcarmo.pixcharges.charge.ChargeStatusChangedEvent;
import com.jezielcarmo.pixcharges.pix.PixProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Clock;
import java.time.Duration;

/**
 * Envia o webhook só depois do commit (AFTER_COMMIT): o cliente nunca é avisado
 * de um pagamento que acabou sendo desfeito por rollback. Roda em outra thread
 * para não travar a resposta da API, com novas tentativas e espera crescente.
 */
@Component
public class WebhookNotifier {

    private static final Logger log = LoggerFactory.getLogger(WebhookNotifier.class);
    private static final int MAX_ATTEMPTS = 3;

    private final RestClient http;
    private final ObjectMapper json;
    private final PixProperties.Webhook config;
    private final WebhookSigner signer;
    private final Clock clock;
    private final Duration baseBackoff;

    @Autowired
    public WebhookNotifier(RestClient.Builder http, ObjectMapper json, PixProperties pix, Clock clock) {
        this(http.build(), json, pix.webhook(), clock, Duration.ofSeconds(1));
    }

    WebhookNotifier(RestClient http, ObjectMapper json, PixProperties.Webhook config, Clock clock, Duration baseBackoff) {
        this.http = http;
        this.json = json;
        this.config = config;
        this.signer = new WebhookSigner(config.secret());
        this.clock = clock;
        this.baseBackoff = baseBackoff;
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onStatusChanged(ChargeStatusChangedEvent event) {
        if (config.url() == null || config.url().isBlank()) {
            log.info("Webhook não configurado; evento {} da cobrança {} não enviado", event.status(), event.chargeId());
            return;
        }
        deliver(event);
    }

    boolean deliver(ChargeStatusChangedEvent event) {
        String body;
        try {
            body = json.writeValueAsString(event);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }

        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            long timestamp = clock.instant().getEpochSecond();
            try {
                http.post()
                        .uri(config.url())
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Webhook-Timestamp", Long.toString(timestamp))
                        .header("X-Webhook-Signature", signer.sign(timestamp, body))
                        .header("X-Webhook-Id", event.chargeId() + ":" + event.status())
                        .body(body)
                        .retrieve()
                        .toBodilessEntity();
                log.info("Webhook {} da cobrança {} entregue", event.status(), event.chargeId());
                return true;
            } catch (RestClientException e) {
                log.warn("Webhook {} falhou (tentativa {}/{}): {}", event.chargeId(), attempt, MAX_ATTEMPTS, e.getMessage());
                if (attempt < MAX_ATTEMPTS) {
                    sleep(baseBackoff.multipliedBy(1L << (attempt - 1)));
                }
            }
        }
        log.error("Webhook da cobrança {} descartado após {} tentativas", event.chargeId(), MAX_ATTEMPTS);
        return false;
    }

    private static void sleep(Duration d) {
        try {
            Thread.sleep(d.toMillis());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
