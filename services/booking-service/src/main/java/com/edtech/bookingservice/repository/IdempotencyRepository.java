package com.edtech.bookingservice.repository;

import com.edtech.bookingservice.domain.IdempotencyRecord;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IdempotencyRepository extends JpaRepository<IdempotencyRecord, UUID> {

    Optional<IdempotencyRecord> findByCallerIdAndIdempotencyKey(UUID callerId, String idempotencyKey);

    Optional<IdempotencyRecord> findByBookingId(UUID bookingId);
}