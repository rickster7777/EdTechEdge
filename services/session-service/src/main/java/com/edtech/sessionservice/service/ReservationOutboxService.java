package com.edtech.sessionservice.service;

import com.edtech.sessionservice.domain.ReservationOutboxEvent;
import com.edtech.sessionservice.domain.SeatReservation;
import com.edtech.sessionservice.messaging.ReservationEvent;
import com.edtech.sessionservice.repository.ReservationOutboxRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReservationOutboxService {

    private final ReservationOutboxRepository outboxRepository;
    private final ObjectMapper objectMapper;

    public ReservationOutboxService(ReservationOutboxRepository outboxRepository, ObjectMapper objectMapper) {
        this.outboxRepository = outboxRepository;
        this.objectMapper = objectMapper;
    }

    public void record(SeatReservation reservation, String eventType) {
        try {
            String payload = objectMapper.writeValueAsString(new ReservationEvent(
                    UUID.randomUUID(), eventType, reservation.getId(), reservation.getReservationRequestId(),
                    reservation.getBookingId(), reservation.getSessionId(), reservation.getStudentId(),
                    reservation.getStatus(), reservation.getExpiresAt(), Instant.now()));
            outboxRepository.save(new ReservationOutboxEvent(
                    reservation.getId(), reservation.getSessionId(), eventType, payload));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialize reservation event", exception);
        }
    }

    @Transactional(readOnly = true)
    public List<ReservationOutboxEvent> pendingEvents() {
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
            event.recordFailure(exception.getMessage() == null
                    ? exception.getClass().getSimpleName() : exception.getMessage());
            outboxRepository.save(event);
        });
    }
}
