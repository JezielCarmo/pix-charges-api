package com.jezielcarmo.pixcharges.charge;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "pix.expiration-job.enabled", havingValue = "true", matchIfMissing = true)
class ExpirationScheduler {

    private static final Logger log = LoggerFactory.getLogger(ExpirationScheduler.class);
    private static final int BATCH = 500;

    private final ChargeService service;

    ExpirationScheduler(ChargeService service) {
        this.service = service;
    }

    @Scheduled(fixedDelayString = "${pix.expiration-job.interval:PT1M}")
    void run() {
        int expired;
        do {
            expired = service.expireOverdue(BATCH);
            if (expired > 0) {
                log.info("{} cobranças expiradas", expired);
            }
        } while (expired == BATCH);
    }
}
