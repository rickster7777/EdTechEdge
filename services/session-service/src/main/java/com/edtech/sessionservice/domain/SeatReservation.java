package com.edtech.sessionservice.domain;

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
@Table(name = "seat_reservations")
public class SeatReservation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, unique = true, length = 200)
    private String reservationRequestId;

    @Column(nullable = false)
    private UUID bookingId;

    @Column(nullable = false)
    private UUID sessionId;

    @Column(nullable = false)
    private UUID studentId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReservationStatus status;

    @Column(nullable = false)
    private Instant expiresAt;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    @Version
    @Column(nullable = false)
    private long version;

    protected SeatReservation() {
    }

    public SeatReservation(String reservationRequestId, UUID bookingId, UUID sessionId,
                           UUID studentId, Instant expiresAt) {
        this.reservationRequestId = reservationRequestId;
        this.bookingId = bookingId;
        this.sessionId = sessionId;
        this.studentId = studentId;
        this.status = ReservationStatus.HELD;
        this.expiresAt = expiresAt;
        this.createdAt = Instant.now();
        this.updatedAt = createdAt;
    }

    public void confirm() {
        status = ReservationStatus.CONFIRMED;
        updatedAt = Instant.now();
    }

    public void release(ReservationStatus terminalStatus) {
        status = terminalStatus;
        updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public String getReservationRequestId() {
        return reservationRequestId;
    }

    public UUID getBookingId() {
        return bookingId;
    }

    public UUID getSessionId() {
        return sessionId;
    }

    public UUID getStudentId() {
        return studentId;
    }

    public ReservationStatus getStatus() {
        return status;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }
}
