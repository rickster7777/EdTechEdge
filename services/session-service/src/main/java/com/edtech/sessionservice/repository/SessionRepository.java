package com.edtech.sessionservice.repository;

import com.edtech.sessionservice.domain.SessionStatus;
import com.edtech.sessionservice.domain.TeachingSession;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SessionRepository extends JpaRepository<TeachingSession, UUID> {

    List<TeachingSession> findByStatusOrderByStartAtAsc(SessionStatus status);

    List<TeachingSession> findByTeacherIdOrderByStartAtAsc(UUID teacherId);

    List<TeachingSession> findByTeacherIdAndStatusOrderByStartAtAsc(UUID teacherId, SessionStatus status);

    Optional<TeachingSession> findByIdAndTeacherId(UUID id, UUID teacherId);

    boolean existsByTeacherIdAndStatusAndStartAtLessThanAndEndAtGreaterThan(
            UUID teacherId, SessionStatus status, Instant endAt, Instant startAt);

    boolean existsByTeacherIdAndStatusAndIdNotAndStartAtLessThanAndEndAtGreaterThan(
            UUID teacherId, SessionStatus status, UUID excludedId, Instant endAt, Instant startAt);
}
