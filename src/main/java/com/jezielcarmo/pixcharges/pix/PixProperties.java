package com.jezielcarmo.pixcharges.pix;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

@Validated
@ConfigurationProperties(prefix = "pix")
public record PixProperties(
        @NotBlank String key,
        @NotBlank String merchantName,
        @NotBlank String merchantCity,
        Duration defaultExpiration,
        Webhook webhook
) {
    public PixProperties {
        if (defaultExpiration == null) {
            defaultExpiration = Duration.ofMinutes(30);
        }
        if (webhook == null) {
            webhook = new Webhook(null, "change-me");
        }
    }

    public record Webhook(String url, String secret) {
    }
}
