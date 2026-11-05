package com.edtech.sessionservice.service;

import com.edtech.sessionservice.domain.SessionOutboxEvent;
import com.edtech.sessionservice.domain.TeachingSession;
import com.edtech.sessionservice.messaging.SessionInventoryEvent;
import com.edtech.sessionservice.repository.SessionOutboxRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SessionOutboxService {

    private final SessionOutboxRepository outboxRepository;
    private final ObjectMapper objectMapper;

    public SessionOutboxService(SessionOutboxRepository outboxRepository, ObjectMapper objectMapper) {
        this.outboxRepository = outboxRepository;
        this.objectMapper = objectMapper;
    }

    public void recordInventoryChange(TeachingSession session) {
        SessionInventoryEvent event = new SessionInventoryEvent(
                UUID.randomUUID(), 1, session.getId(), session.getVersion(), session.getTeacherId(),
                session.getTitle(), session.getDescription(), session.getSessionType(), session.getCapacity(),
                session.getStartAt(), session.getEndAt(), session.getTimeZone(), session.getStatus(), Instant.now());
        try {
            outboxRepository.save(new SessionOutboxEvent(session.getId(), session.getVersion(),
                    objectMapper.writeValueAsString(event)));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialize session inventory event", exception);
        }
    }

    @Transactional(readOnly = true)
    public List<SessionOutboxEvent> pendingEvents() {
        return outboxRepository.findTop50ByPublishedAtIsNullOrderByCreatedAtAsc();
    }

    @Transactional
    public void markPublished(UUID eventId) {
        outboxRepository.findById(eventId).ifPresent(event -> {
            event.markPublished();
            outboxRepository.save(event);
        });
    }

    @Transactional
    public void recordFailure(UUID eventId, Exception exception) {
        outboxRepository.findById(eventId).ifPresent(event -> {
            event.recordFailure(exception.getMessage() == null ? exception.getClass().getSimpleName()
                    : exception.getMessage());
            outboxRepository.save(event);
        });
    }
}