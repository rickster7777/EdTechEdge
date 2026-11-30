package com.edtech.bookingservice.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "booking_outbox_events", indexes = {
        @Index(name = "idx_booking_outbox_pending", columnList = "published_at, created_at")
})
public class BookingOutboxEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private UUID bookingId;

    @Column(nullable = false, length = 50)
    private String eventType;

    @Column(nullable = false, length = 10000)
    private String payload;

    @Column(nullable = false)
    private Instant createdAt;

    private Instant publishedAt;

    @Column(nullable = false)
    private int attempts;

    @Column(length = 1000)
    private String lastError;

    protected BookingOutboxEvent() {
    }

    public BookingOutboxEvent(UUID bookingId, String eventType, String payload) {
        this.bookingId = bookingId;
        this.eventType = eventType;
        this.payload = payload;
        this.createdAt = Instant.now();
    }

    public void markPublished() {
        publishedAt = Instant.now();
        lastError = null;
    }

    public void recordFailure(String error) {
        attempts++;
        lastError = error.length() > 1000 ? error.substring(0, 1000) : error;
    }

    public UUID getId() {
        return id;
    }

    public UUID getBookingId() {
        return bookingId;
    }

    public String getPayload() {
        return payload;
    }
}
