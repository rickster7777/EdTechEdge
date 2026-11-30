package com.edtech.sessionservice.repository;

import com.edtech.sessionservice.domain.ReservationStatus;
import com.edtech.sessionservice.domain.SeatReservation;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SeatReservationRepository extends JpaRepository<SeatReservation, UUID> {

    Optional<SeatReservation> findByReservationRequestId(String reservationRequestId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select reservation from SeatReservation reservation where reservation.id = :id")
    Optional<SeatReservation> findByIdForUpdate(@Param("id") UUID id);

    List<SeatReservation> findTop100ByStatusAndExpiresAtLessThanEqualOrderByExpiresAtAsc(
            ReservationStatus status, Instant expiresAt);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select reservation from SeatReservation reservation "
            + "where reservation.sessionId = :sessionId and reservation.status in :statuses")
    List<SeatReservation> findBySessionIdAndStatusInForUpdate(
            @Param("sessionId") UUID sessionId, @Param("statuses") List<ReservationStatus> statuses);
}
