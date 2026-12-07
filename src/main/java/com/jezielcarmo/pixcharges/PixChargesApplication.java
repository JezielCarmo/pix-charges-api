package com.jezielcarmo.pixcharges;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.time.Clock;

@OpenAPIDefinition(info = @Info(
        title = "API de Cobranças Pix",
        version = "1.0.0",
        description = "Cobranças Pix com BR Code (copia e cola) e QR Code no padrão do Banco Central, "
                + "idempotência e webhooks assinados. Pagamento simulado (ambiente de demonstração)."))
@EnableAsync
@EnableScheduling
@SpringBootApplication
@ConfigurationPropertiesScan
public class PixChargesApplication {

    public static void main(String[] args) {
        SpringApplication.run(PixChargesApplication.class, args);
    }

    /** Relógio injetável: nos testes, dá para "avançar o tempo" sem esperar. */
    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
