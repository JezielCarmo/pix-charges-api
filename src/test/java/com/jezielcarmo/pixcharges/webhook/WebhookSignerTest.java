package com.jezielcarmo.pixcharges.webhook;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class WebhookSignerTest {

    private final WebhookSigner signer = new WebhookSigner("segredo");

    @Test
    void signatureVerifiesForTheSameTimestampAndBody() {
        String signature = signer.sign(1_700_000_000L, "{\"status\":\"PAID\"}");

        assertThat(signature).startsWith("sha256=").hasSize(7 + 64);
        assertThat(signer.verify(1_700_000_000L, "{\"status\":\"PAID\"}", signature)).isTrue();
    }

    @Test
    void tamperedBodyOrReplayedTimestampFails() {
        String signature = signer.sign(1_700_000_000L, "{\"status\":\"PAID\"}");

        assertThat(signer.verify(1_700_000_000L, "{\"status\":\"CANCELLED\"}", signature)).isFalse();
        assertThat(signer.verify(1_700_000_999L, "{\"status\":\"PAID\"}", signature)).isFalse();
    }

    @Test
    void differentSecretProducesDifferentSignature() {
        assertThat(new WebhookSigner("outro").sign(1L, "x")).isNotEqualTo(signer.sign(1L, "x"));
    }
}
