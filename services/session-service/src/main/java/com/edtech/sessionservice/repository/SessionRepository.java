package com.edtech.sessionservice.repository;

import com.edtech.sessionservice.domain.SessionStatus;
import com.edtech.sessionservice.domain.TeachingSession;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;

public interface SessionRepository extends JpaRepository<TeachingSession, UUID> {

    List<TeachingSession> findByStatusOrderByStartAtAsc(SessionStatus status);

    List<TeachingSession> findByTeacherIdOrderByStartAtAsc(UUID teacherId);

    List<TeachingSession> findByTeacherIdAndStatusOrderByStartAtAsc(UUID teacherId, SessionStatus status);

    Optional<TeachingSession> findByIdAndTeacherId(UUID id, UUID teacherId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select session from TeachingSession session where session.id = :id")
    Optional<TeachingSession> findByIdForUpdate(@Param("id") UUID id);

    boolean existsByTeacherIdAndStatusAndStartAtLessThanAndEndAtGreaterThan(
            UUID teacherId, SessionStatus status, Instant endAt, Instant startAt);

    boolean existsByTeacherIdAndStatusAndIdNotAndStartAtLessThanAndEndAtGreaterThan(
            UUID teacherId, SessionStatus status, UUID excludedId, Instant endAt, Instant startAt);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = "update sessions set available_seats = available_seats - 1, "
            + "version = version + 1, updated_at = :now "
            + "where id = :id and status = 'PUBLISHED' and start_at > :now and available_seats > 0",
            nativeQuery = true)
    int claimSeat(@Param("id") UUID id, @Param("now") Instant now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = "update sessions set available_seats = available_seats + 1, "
            + "version = version + 1, updated_at = :now "
            + "where id = :id and available_seats < capacity",
            nativeQuery = true)
    int restoreSeat(@Param("id") UUID id, @Param("now") Instant now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = "update sessions set available_seats = capacity, version = version + 1, updated_at = :now "
            + "where id = :id",
            nativeQuery = true)
    int resetAvailability(@Param("id") UUID id, @Param("now") Instant now);
}
