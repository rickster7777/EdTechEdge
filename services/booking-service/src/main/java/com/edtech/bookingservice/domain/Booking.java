package com.edtech.bookingservice.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "bookings")
public class Booking {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private UUID sessionId;

    @Column(nullable = false)
    private UUID studentId;

    private UUID teacherId;

    private UUID reservationId;

    @Column(nullable = false, unique = true, length = 200)
    private String reservationRequestId;

    private Instant expiresAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BookingStatus status;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    @Version
    @Column(nullable = false)
    private long version;

    protected Booking() {
    }

    public Booking(UUID sessionId, UUID studentId, UUID teacherId, String reservationRequestId) {
        this.sessionId = sessionId;
        this.studentId = studentId;
        this.teacherId = teacherId;
        this.reservationRequestId = reservationRequestId;
        this.status = BookingStatus.PENDING;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    public void setReservation(UUID reservationId, Instant expiresAt) {
        this.reservationId = reservationId;
        this.expiresAt = expiresAt;
        this.updatedAt = Instant.now();
    }

    public void setTeacherId(UUID teacherId) {
        this.teacherId = teacherId;
        this.updatedAt = Instant.now();
    }

    public void confirm() {
        status = BookingStatus.CONFIRMED;
        updatedAt = Instant.now();
    }

    public void cancel() {
        if (status == BookingStatus.CONFIRMED || status == BookingStatus.PENDING) {
            status = BookingStatus.CANCELLED;
            updatedAt = Instant.now();
        }
    }

    public void expire() {
        if (status == BookingStatus.PENDING) {
            status = BookingStatus.EXPIRED;
            updatedAt = Instant.now();
        }
    }

    public void touch() {
        updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getSessionId() {
        return sessionId;
    }

    public UUID getStudentId() {
        return studentId;
    }

    public UUID getTeacherId() {
        return teacherId;
    }

    public UUID getReservationId() {
        return reservationId;
    }

    public String getReservationRequestId() {
        return reservationRequestId;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public BookingStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}