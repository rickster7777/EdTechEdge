package com.edtech.bookingservice.service;

import com.edtech.bookingservice.domain.Booking;
import com.edtech.bookingservice.domain.BookingOutboxEvent;
import com.edtech.bookingservice.messaging.BookingEvent;
import com.edtech.bookingservice.repository.BookingOutboxRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BookingOutboxService {

    private final BookingOutboxRepository outboxRepository;
    private final ObjectMapper objectMapper;

    public BookingOutboxService(BookingOutboxRepository outboxRepository, ObjectMapper objectMapper) {
        this.outboxRepository = outboxRepository;
        this.objectMapper = objectMapper;
    }

    public void record(Booking booking, String eventType) {
        try {
            String payload = objectMapper.writeValueAsString(new BookingEvent(
                    UUID.randomUUID(), eventType, booking.getId(), booking.getStudentId(),
                    booking.getTeacherId(), booking.getSessionId(), Instant.now()));
            outboxRepository.save(new BookingOutboxEvent(booking.getId(), eventType, payload));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialize booking event", exception);
        }
    }

    @Transactional(readOnly = true)
    public List<BookingOutboxEvent> pendingEvents() {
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
