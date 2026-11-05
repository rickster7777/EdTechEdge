package com.edtech.sessionservice.repository;

import com.edtech.sessionservice.domain.SessionOutboxEvent;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SessionOutboxRepository extends JpaRepository<SessionOutboxEvent, UUID> {

    List<SessionOutboxEvent> findTop50ByPublishedAtIsNullOrderByCreatedAtAsc();

    long countBySessionId(UUID sessionId);
}