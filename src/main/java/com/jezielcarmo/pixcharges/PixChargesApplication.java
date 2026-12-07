package com.jezielcarmo.pixcharges;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.time.Clock;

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
