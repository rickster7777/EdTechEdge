package com.edtech.bookingservice.repository;

import com.edtech.bookingservice.domain.Booking;
import com.edtech.bookingservice.domain.BookingStatus;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.QueryHint;

public interface BookingRepository extends JpaRepository<Booking, UUID> {

    Optional<Booking> findByIdAndStudentId(UUID id, UUID studentId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "5000"))
    @org.springframework.data.jpa.repository.Query("select b from Booking b where b.id = :id")
    Optional<Booking> findByIdForUpdate(@Param("id") UUID id);

    List<Booking> findByStudentIdOrderByCreatedAtDesc(UUID studentId);

    boolean existsBySessionIdAndStudentId(UUID sessionId, UUID studentId);

    boolean existsBySessionIdAndStudentIdAndStatusIn(
            UUID sessionId, UUID studentId, List<BookingStatus> statuses);

    List<Booking> findBySessionIdAndStatusIn(UUID sessionId, List<BookingStatus> statuses);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select b from Booking b "
            + "where b.sessionId = :sessionId and b.status in :statuses")
    List<Booking> findBySessionIdAndStatusInForUpdate(
            @Param("sessionId") UUID sessionId, @Param("statuses") List<BookingStatus> statuses);

    long countByStudentIdAndStatusIn(UUID studentId, List<BookingStatus> statuses);

    List<Booking> findTop10ByStatusOrderByUpdatedAtAsc(BookingStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "5000"))
    @org.springframework.data.jpa.repository.Query("select b from Booking b where b.id = :id and b.studentId = :studentId")
    Optional<Booking> findByIdAndStudentIdForUpdate(@Param("id") UUID id, @Param("studentId") UUID studentId);
}