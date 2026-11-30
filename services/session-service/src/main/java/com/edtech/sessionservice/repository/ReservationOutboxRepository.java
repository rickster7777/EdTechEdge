package com.edtech.sessionservice.repository;

import com.edtech.sessionservice.domain.ReservationOutboxEvent;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReservationOutboxRepository extends JpaRepository<ReservationOutboxEvent, UUID> {

    List<ReservationOutboxEvent> findTop50ByPublishedAtIsNullOrderByCreatedAtAsc();
}
