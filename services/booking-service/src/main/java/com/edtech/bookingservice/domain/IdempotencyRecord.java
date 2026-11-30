package com.edtech.bookingservice.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "idempotency_records", uniqueConstraints = @UniqueConstraint(
        name = "uk_idempotency_caller_key", columnNames = {"caller_id", "idempotency_key"}))
public class IdempotencyRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private UUID callerId;

    @Column(nullable = false, length = 200)
    private String idempotencyKey;

    @Column(nullable = false, length = 64)
    private String requestHash;

    private UUID bookingId;

    @Column(nullable = false)
    private int responseStatus;

    @Column(nullable = false, length = 4000)
    private String responseBody;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    protected IdempotencyRecord() {
    }

    public IdempotencyRecord(UUID callerId, String idempotencyKey, String requestHash,
                             int responseStatus, String responseBody) {
        this(callerId, idempotencyKey, requestHash, null, responseStatus, responseBody);
    }

    public IdempotencyRecord(UUID callerId, String idempotencyKey, String requestHash, UUID bookingId,
                             int responseStatus, String responseBody) {
        this.callerId = callerId;
        this.idempotencyKey = idempotencyKey;
        this.requestHash = requestHash;
        this.bookingId = bookingId;
        this.responseStatus = responseStatus;
        this.responseBody = responseBody;
        this.createdAt = Instant.now();
    }

    public void updateResponse(int responseStatus, String responseBody) {
        this.responseStatus = responseStatus;
        this.responseBody = responseBody;
    }

    public UUID getCallerId() {
        return callerId;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public String getRequestHash() {
        return requestHash;
    }

    public int getResponseStatus() {
        return responseStatus;
    }

    public String getResponseBody() {
        return responseBody;
    }

    public UUID getBookingId() {
        return bookingId;
    }
}