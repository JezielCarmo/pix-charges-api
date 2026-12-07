package com.jezielcarmo.pixcharges.charge;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ChargeRepository extends JpaRepository<Charge, UUID> {

    Optional<Charge> findByIdempotencyKey(String idempotencyKey);

    List<Charge> findByStatusAndExpiresAtLessThanEqual(ChargeStatus status, Instant now, Pageable page);
}
