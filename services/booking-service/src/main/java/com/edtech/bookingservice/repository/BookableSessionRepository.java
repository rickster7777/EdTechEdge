package com.edtech.bookingservice.repository;

import com.edtech.bookingservice.domain.BookableSession;
import com.edtech.bookingservice.domain.InventoryStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BookableSessionRepository extends JpaRepository<BookableSession, UUID> {

    @Query("select session from BookableSession session where session.status = :status "
            + "and session.startAt > :startAt and session.bookedCount < session.maxCapacity "
            + "order by session.startAt asc")
    List<BookableSession> findAvailable(@Param("status") InventoryStatus status,
                                        @Param("startAt") Instant startAt);

    @Modifying
        @Query(value = "update bookable_sessions set booked_count = booked_count + 1, version = version + 1 "
            + "where id = :sessionId and status = 'PUBLISHED' and booked_count < max_capacity", nativeQuery = true)
    int claimSeat(@Param("sessionId") UUID sessionId);

    @Modifying
        @Query(value = "update bookable_sessions set booked_count = booked_count - 1, version = version + 1 "
            + "where id = :sessionId and booked_count > 0", nativeQuery = true)
    int releaseSeat(@Param("sessionId") UUID sessionId);
}