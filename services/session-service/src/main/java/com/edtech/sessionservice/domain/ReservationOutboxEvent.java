package com.edtech.sessionservice.domain;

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
@Table(name = "reservation_outbox_events", indexes = {
        @Index(name = "idx_reservation_outbox_pending", columnList = "published_at, created_at")
})
public class ReservationOutboxEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private UUID reservationId;

    @Column(nullable = false)
    private UUID sessionId;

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

    protected ReservationOutboxEvent() {
    }

    public ReservationOutboxEvent(UUID reservationId, UUID sessionId, String eventType, String payload) {
        this.reservationId = reservationId;
        this.sessionId = sessionId;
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

    public UUID getSessionId() {
        return sessionId;
    }

    public String getPayload() {
        return payload;
    }
}
