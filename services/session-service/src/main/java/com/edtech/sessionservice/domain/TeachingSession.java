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
@Table(name = "sessions")
public class TeachingSession {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private UUID teacherId;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(length = 2000)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SessionType sessionType;

    @Column(nullable = false)
    private int capacity;

    @Column(nullable = false)
    private int availableSeats;

    @Column(nullable = false)
    private Instant startAt;

    @Column(nullable = false)
    private Instant endAt;

    @Column(nullable = false, length = 100)
    private String timeZone;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SessionStatus status;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    @Version
    @Column(nullable = false)
    private long version;

    protected TeachingSession() {
    }

    public TeachingSession(UUID teacherId, String title, String description, SessionType sessionType,
                           int capacity, Instant startAt, Instant endAt, String timeZone) {
        this.teacherId = teacherId;
        this.title = title;
        this.description = description;
        this.sessionType = sessionType;
        this.capacity = capacity;
        this.availableSeats = capacity;
        this.startAt = startAt;
        this.endAt = endAt;
        this.timeZone = timeZone;
        this.status = SessionStatus.DRAFT;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    public void update(String title, String description, SessionType sessionType, int capacity,
                       Instant startAt, Instant endAt, String timeZone) {
        int occupiedSeats = this.capacity - availableSeats;
        this.title = title;
        this.description = description;
        this.sessionType = sessionType;
        this.capacity = capacity;
        this.availableSeats = capacity - occupiedSeats;
        this.startAt = startAt;
        this.endAt = endAt;
        this.timeZone = timeZone;
        this.updatedAt = Instant.now();
    }

    public void setStatus(SessionStatus status) {
        this.status = status;
        this.updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getTeacherId() {
        return teacherId;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public SessionType getSessionType() {
        return sessionType;
    }

    public int getCapacity() {
        return capacity;
    }

    public int getAvailableSeats() {
        return availableSeats;
    }

    public int getOccupiedSeats() {
        return capacity - availableSeats;
    }

    public Instant getStartAt() {
        return startAt;
    }

    public Instant getEndAt() {
        return endAt;
    }

    public String getTimeZone() {
        return timeZone;
    }

    public SessionStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public long getVersion() {
        return version;
    }
}
