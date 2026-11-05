package com.edtech.bookingservice.dto;

import com.edtech.bookingservice.domain.BookableSession;
import com.edtech.bookingservice.domain.InventoryStatus;
import com.edtech.bookingservice.domain.SessionType;
import java.time.Instant;
import java.util.UUID;

public record BookableSessionResponse(UUID id, UUID teacherId, String title, String description,
                                      SessionType sessionType, int capacity, int bookedCount,
                                      int availableSeats, Instant startAt, Instant endAt,
                                      String timeZone, InventoryStatus status) {
    public static BookableSessionResponse from(BookableSession session) {
        return new BookableSessionResponse(session.getId(), session.getTeacherId(), session.getTitle(),
                session.getDescription(), session.getSessionType(), session.getMaxCapacity(),
                session.getBookedCount(), Math.max(0, session.getMaxCapacity() - session.getBookedCount()),
                session.getStartAt(), session.getEndAt(), session.getTimeZone(), session.getStatus());
    }
}