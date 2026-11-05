package com.edtech.bookingservice.domain;

import com.edtech.bookingservice.messaging.SessionInventoryEvent;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "bookable_sessions")
public class BookableSession {

    @Id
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
    private int maxCapacity;

    @Column(nullable = false)
    private int bookedCount;

    @Column(nullable = false)
    private Instant startAt;

    @Column(nullable = false)
    private Instant endAt;

    @Column(nullable = false, length = 100)
    private String timeZone;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private InventoryStatus status;

    @Column(nullable = false)
    private long sourceVersion;

    @Version
    @Column(nullable = false)
    private long version;

    @Column(nullable = false)
    private Instant updatedAt;

    protected BookableSession() {
    }

    public BookableSession(SessionInventoryEvent event) {
        this.id = event.sessionId();
        this.bookedCount = 0;
        applyEvent(event);
    }

    public void apply(SessionInventoryEvent event) {
        applyEvent(event);
    }

    private void applyEvent(SessionInventoryEvent event) {
        this.teacherId = event.teacherId();
        this.title = event.title();
        this.description = event.description();
        this.sessionType = event.sessionType();
        this.maxCapacity = Math.max(event.capacity(), bookedCount);
        this.startAt = event.startAt();
        this.endAt = event.endAt();
        this.timeZone = event.timeZone();
        this.sourceVersion = event.sessionVersion();
        this.status = event.status() == null ? InventoryStatus.CLOSED
                : InventoryStatus.valueOf(event.status().name());
        if (event.capacity() < bookedCount && this.status == InventoryStatus.PUBLISHED) {
            this.status = InventoryStatus.CLOSED;
        }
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

    public int getMaxCapacity() {
        return maxCapacity;
    }

    public int getBookedCount() {
        return bookedCount;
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

    public InventoryStatus getStatus() {
        return status;
    }

    public long getSourceVersion() {
        return sourceVersion;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}