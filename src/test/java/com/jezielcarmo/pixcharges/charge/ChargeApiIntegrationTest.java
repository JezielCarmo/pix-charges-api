package com.jezielcarmo.pixcharges.charge;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jezielcarmo.pixcharges.webhook.WebhookSigner;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Sobe a aplicação inteira contra um PostgreSQL real em container e exercita a API de ponta a ponta. */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(properties = "pix.expiration-job.enabled=false")
@AutoConfigureMockMvc
class ChargeApiIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    static final String SECRET = "segredo-de-teste";
    static final Instant START = Instant.parse("2026-12-06T12:00:00Z");
    static final List<ReceivedWebhook> webhooks = new CopyOnWriteArrayList<>();
    static final HttpServer receiver = startReceiver();

    record ReceivedWebhook(long timestamp, String signature, String body) {
    }

    @DynamicPropertySource
    static void webhookProps(DynamicPropertyRegistry registry) {
        registry.add("pix.webhook.url", () -> "http://localhost:" + receiver.getAddress().getPort() + "/hook");
        registry.add("pix.webhook.secret", () -> SECRET);
    }

    @TestConfiguration
    static class ClockConfig {
        @Bean
        @Primary
        MutableClock testClock() {
            return new MutableClock(START);
        }
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired MutableClock clock;

    @BeforeEach
    void reset() {
        webhooks.clear();
        clock.set(START);
    }

    @AfterAll
    static void stopReceiver() {
        receiver.stop(0);
    }

    @Test
    void createsChargeWithValidBrCode() throws Exception {
        create(key(), "{\"amount\": 49.90, \"description\": \"Pedido 1042\"}")
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.amount").value(49.90))
                .andExpect(jsonPath("$.txid").isString())
                .andExpect(jsonPath("$.pixCopyPaste").value(org.hamcrest.Matchers.startsWith("000201")))
                .andExpect(jsonPath("$.expiresAt").value("2026-12-06T12:30:00Z"));
    }

    @Test
    void sameIdempotencyKeyReturnsTheSameCharge() throws Exception {
        String key = key();
        String body = "{\"amount\": 10.00}";
        JsonNode first = read(create(key, body).andExpect(status().isCreated()));

        JsonNode second = read(create(key, body)
                .andExpect(status().isOk())
                .andExpect(header().string("Idempotent-Replayed", "true")));

        assertThat(second.get("id").asText()).isEqualTo(first.get("id").asText());
    }

    @Test
    void reusingKeyWithDifferentBodyIsRejected() throws Exception {
        String key = key();
        create(key, "{\"amount\": 10.00}").andExpect(status().isCreated());
        create(key, "{\"amount\": 99.00}")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.title").value("Idempotency-Key reutilizada"));
    }

    @Test
    void validatesInput() throws Exception {
        mvc.perform(post("/charges").contentType(MediaType.APPLICATION_JSON).content("{\"amount\": 10}"))
                .andExpect(status().isBadRequest());
        create(key(), "{\"amount\": 0}").andExpect(status().isBadRequest());
        create(key(), "{\"amount\": 10.999}").andExpect(status().isBadRequest());
        create("curta", "{\"amount\": 10}").andExpect(status().isBadRequest());
    }

    @Test
    void paysOnceAndSendsSignedWebhook() throws Exception {
        String id = read(create(key(), "{\"amount\": 25.00}")).get("id").asText();

        mvc.perform(post("/charges/{id}/pay", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAID"))
                .andExpect(jsonPath("$.paidAt").isString());

        mvc.perform(post("/charges/{id}/pay", id)).andExpect(status().isConflict());

        ReceivedWebhook hook = awaitWebhook(id, "PAID");
        assertThat(new WebhookSigner(SECRET).verify(hook.timestamp(), hook.body(), hook.signature())).isTrue();
    }

    @Test
    void paymentAfterExpirationIsRefusedAndChargeIsExpired() throws Exception {
        String id = read(create(key(), "{\"amount\": 15.00, \"expiresInSeconds\": 60}")).get("id").asText();

        clock.advance(Duration.ofMinutes(2));

        mvc.perform(post("/charges/{id}/pay", id)).andExpect(status().isConflict());
        mvc.perform(get("/charges/{id}", id)).andExpect(jsonPath("$.status").value("EXPIRED"));
    }

    @Test
    void expirationJobExpiresOverduePendingCharges() throws Exception {
        String id = read(create(key(), "{\"amount\": 5.00, \"expiresInSeconds\": 60}")).get("id").asText();
        clock.advance(Duration.ofMinutes(5));

        mvc.perform(post("/charges/expire-overdue")).andExpect(status().isNoContent());

        mvc.perform(get("/charges/{id}", id)).andExpect(jsonPath("$.status").value("EXPIRED"));
    }

    @Test
    void cancelsPendingChargeButNotPaidOne() throws Exception {
        String pending = read(create(key(), "{\"amount\": 7.00}")).get("id").asText();
        mvc.perform(post("/charges/{id}/cancel", pending)).andExpect(jsonPath("$.status").value("CANCELLED"));

        String paid = read(create(key(), "{\"amount\": 8.00}")).get("id").asText();
        mvc.perform(post("/charges/{id}/pay", paid)).andExpect(status().isOk());
        mvc.perform(post("/charges/{id}/cancel", paid)).andExpect(status().isConflict());
    }

    @Test
    void servesQrCodeAsPng() throws Exception {
        String id = read(create(key(), "{\"amount\": 12.34}")).get("id").asText();

        byte[] png = mvc.perform(get("/charges/{id}/qrcode", id))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andReturn().getResponse().getContentAsByteArray();

        assertThat(png).startsWith((byte) 0x89, (byte) 'P', (byte) 'N', (byte) 'G');
    }

    @Test
    void unknownChargeReturns404() throws Exception {
        mvc.perform(get("/charges/{id}", UUID.randomUUID()))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    private ResultActions create(String idempotencyKey, String body) throws Exception {
        return mvc.perform(post("/charges")
                .header("Idempotency-Key", idempotencyKey)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private JsonNode read(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private static String key() {
        return UUID.randomUUID().toString();
    }

    private ReceivedWebhook awaitWebhook(String chargeId, String status) throws Exception {
        for (int i = 0; i < 50; i++) {
            for (ReceivedWebhook hook : webhooks) {
                JsonNode body = json.readTree(hook.body());
                if (body.get("chargeId").asText().equals(chargeId) && body.get("status").asText().equals(status)) {
                    return hook;
                }
            }
            Thread.sleep(100);
        }
        throw new AssertionError("Webhook " + status + " da cobrança " + chargeId + " não chegou");
    }

    private static HttpServer startReceiver() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.createContext("/hook", exchange -> {
                String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                webhooks.add(new ReceivedWebhook(
                        Long.parseLong(exchange.getRequestHeaders().getFirst("X-Webhook-Timestamp")),
                        exchange.getRequestHeaders().getFirst("X-Webhook-Signature"),
                        body));
                exchange.sendResponseHeaders(204, -1);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Relógio que o teste avança à vontade para simular a passagem do tempo. */
    static class MutableClock extends Clock {
        private volatile Instant now;

        MutableClock(Instant start) {
            this.now = start;
        }

        void set(Instant instant) {
            now = instant;
        }

        void advance(Duration d) {
            now = now.plus(d);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
