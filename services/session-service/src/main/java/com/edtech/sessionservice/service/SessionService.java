package com.edtech.sessionservice.service;

import com.edtech.sessionservice.domain.SessionStatus;
import com.edtech.sessionservice.domain.SessionType;
import com.edtech.sessionservice.domain.TeachingSession;
import com.edtech.sessionservice.domain.TeacherScheduleLock;
import com.edtech.sessionservice.dto.SessionRequest;
import com.edtech.sessionservice.dto.SessionResponse;
import com.edtech.sessionservice.exception.SessionAccessDeniedException;
import com.edtech.sessionservice.exception.SessionConflictException;
import com.edtech.sessionservice.exception.SessionNotFoundException;
import com.edtech.sessionservice.repository.SessionRepository;
import com.edtech.sessionservice.repository.TeacherScheduleLockRepository;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SessionService {

    private final SessionRepository sessionRepository;
    private final TeacherScheduleLockRepository scheduleLockRepository;
    private final SessionOutboxService outboxService;
    private final SessionReservationService reservationService;
    private final JdbcTemplate jdbcTemplate;

    public SessionService(SessionRepository sessionRepository,
                          TeacherScheduleLockRepository scheduleLockRepository,
                          SessionOutboxService outboxService,
                          SessionReservationService reservationService,
                          JdbcTemplate jdbcTemplate) {
        this.sessionRepository = sessionRepository;
        this.scheduleLockRepository = scheduleLockRepository;
        this.outboxService = outboxService;
        this.reservationService = reservationService;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional
    public SessionResponse create(UUID teacherId, SessionRequest request) {
        validate(request);
        acquireTeacherLock(teacherId);
        TeachingSession session = new TeachingSession(teacherId, request.title().trim(), request.description(),
                request.sessionType(), request.capacity(), request.startAt().toInstant(),
                request.endAt().toInstant(), request.timeZone());
        return toResponse(sessionRepository.save(session));
    }

    @Transactional(readOnly = true)
    public SessionResponse get(UUID id, UUID testTeacherId) {
        TeachingSession session = findSession(id);
        ensureVisible(session, testTeacherId);
        return toResponse(session);
    }

    @Transactional(readOnly = true)
    public List<SessionResponse> list(UUID teacherId, UUID testTeacherId) {
        List<TeachingSession> sessions;
        if (teacherId == null) {
            sessions = sessionRepository.findByStatusOrderByStartAtAsc(SessionStatus.PUBLISHED);
        } else {
            if (!teacherId.equals(testTeacherId)) {
                throw new SessionAccessDeniedException();
            }
            sessions = sessionRepository.findByTeacherIdOrderByStartAtAsc(teacherId);
        }
        return sessions.stream().map(this::toResponse).toList();
    }

    @Transactional
    public SessionResponse update(UUID id, UUID teacherId, SessionRequest request) {
        validate(request);
        acquireTeacherLock(teacherId);
        TeachingSession session = findOwnedSession(id, teacherId);
        if (session.getStatus() == SessionStatus.CANCELLED) {
            throw new SessionConflictException("Cancelled sessions cannot be updated");
        }
        if (request.capacity() < session.getOccupiedSeats()) {
            throw new SessionConflictException("Capacity cannot be lower than existing reservations");
        }
        if (session.getStatus() == SessionStatus.PUBLISHED) {
            ensureNoOverlap(teacherId, session.getId(), request.startAt().toInstant(), request.endAt().toInstant());
        }
        session.update(request.title().trim(), request.description(), request.sessionType(), request.capacity(),
                request.startAt().toInstant(), request.endAt().toInstant(), request.timeZone());
        TeachingSession saved = sessionRepository.saveAndFlush(session);
        if (saved.getStatus() == SessionStatus.PUBLISHED) {
            outboxService.recordInventoryChange(saved);
        }
        return toResponse(saved);
    }

    @Transactional
    public SessionResponse publish(UUID id, UUID teacherId) {
        acquireTeacherLock(teacherId);
        TeachingSession session = findOwnedSession(id, teacherId);
        if (session.getStatus() == SessionStatus.CANCELLED) {
            throw new SessionConflictException("Cancelled sessions cannot be published");
        }
        ensureNoOverlap(teacherId, session.getId(), session.getStartAt(), session.getEndAt());
        session.setStatus(SessionStatus.PUBLISHED);
        TeachingSession saved = sessionRepository.saveAndFlush(session);
        outboxService.recordInventoryChange(saved);
        return toResponse(saved);
    }

    @Transactional
    public SessionResponse unpublish(UUID id, UUID teacherId) {
        acquireTeacherLock(teacherId);
        TeachingSession session = findOwnedSession(id, teacherId);
        if (session.getStatus() == SessionStatus.CANCELLED) {
            throw new SessionConflictException("Cancelled sessions cannot be unpublished");
        }
        session.setStatus(SessionStatus.DRAFT);
        TeachingSession saved = sessionRepository.saveAndFlush(session);
        reservationService.releaseHoldsForSession(session.getId());
        TeachingSession current = findSession(saved.getId());
        outboxService.recordInventoryChange(current);
        return toResponse(current);
    }

    @Transactional
    public SessionResponse cancel(UUID id, UUID teacherId) {
        acquireTeacherLock(teacherId);
        TeachingSession session = findOwnedSession(id, teacherId);
        session.setStatus(SessionStatus.CANCELLED);
        TeachingSession saved = sessionRepository.saveAndFlush(session);
        reservationService.releaseAllForCancelledSession(session.getId());
        TeachingSession current = findSession(saved.getId());
        outboxService.recordInventoryChange(current);
        return toResponse(current);
    }

    private void validate(SessionRequest request) {
        if (!request.endAt().toInstant().isAfter(request.startAt().toInstant())) {
            throw new IllegalArgumentException("Session end time must be after its start time");
        }
        if (request.capacity() < 1 || request.capacity() > 5) {
            throw new IllegalArgumentException("Session capacity must be between 1 and 5");
        }
        if (request.sessionType() == SessionType.ONE_TO_ONE && request.capacity() != 1) {
            throw new IllegalArgumentException("ONE_TO_ONE sessions must have capacity 1");
        }

        ZoneId zoneId = ZoneId.of(request.timeZone());
        validateZoneOffset(request.startAt(), zoneId, "startAt");
        validateZoneOffset(request.endAt(), zoneId, "endAt");
    }

    private void validateZoneOffset(OffsetDateTime dateTime, ZoneId zoneId, String field) {
        ZoneOffset expected = zoneId.getRules().getOffset(dateTime.toInstant());
        if (!expected.equals(dateTime.getOffset())) {
            throw new IllegalArgumentException(field + " offset does not match timeZone " + zoneId);
        }
    }

    private void acquireTeacherLock(UUID teacherId) {
        String databaseProduct = jdbcTemplate.execute(
                (ConnectionCallback<String>) connection -> connection.getMetaData().getDatabaseProductName());
        String insertSql = "H2".equalsIgnoreCase(databaseProduct)
                ? "merge into teacher_schedule_locks (teacher_id) key (teacher_id) values (?)"
                : "insert into teacher_schedule_locks (teacher_id) values (?) on conflict (teacher_id) do nothing";
        jdbcTemplate.update(insertSql, teacherId);
        scheduleLockRepository.findByTeacherIdForUpdate(teacherId)
                .orElseThrow(() -> new IllegalStateException("Unable to lock teacher schedule"));
    }

    private void ensureNoOverlap(UUID teacherId, UUID excludedSessionId, Instant startAt, Instant endAt) {
        boolean overlaps = excludedSessionId == null
                ? sessionRepository.existsByTeacherIdAndStatusAndStartAtLessThanAndEndAtGreaterThan(
                        teacherId, SessionStatus.PUBLISHED, endAt, startAt)
                : sessionRepository.existsByTeacherIdAndStatusAndIdNotAndStartAtLessThanAndEndAtGreaterThan(
                        teacherId, SessionStatus.PUBLISHED, excludedSessionId, endAt, startAt);
        if (overlaps) {
            throw new SessionConflictException("Published sessions for a teacher cannot overlap");
        }
    }

    private TeachingSession findOwnedSession(UUID id, UUID teacherId) {
        return sessionRepository.findByIdAndTeacherId(id, teacherId)
                .orElseThrow(() -> new SessionNotFoundException(id));
    }

    private TeachingSession findSession(UUID id) {
        return sessionRepository.findById(id).orElseThrow(() -> new SessionNotFoundException(id));
    }

    private void ensureVisible(TeachingSession session, UUID testTeacherId) {
        if (session.getStatus() != SessionStatus.PUBLISHED
                && !session.getTeacherId().equals(testTeacherId)) {
            throw new SessionNotFoundException(session.getId());
        }
    }

    private SessionResponse toResponse(TeachingSession session) {
        return new SessionResponse(session.getId(), session.getTeacherId(), session.getTitle(),
                session.getDescription(), session.getSessionType(), session.getCapacity(),
                session.getAvailableSeats(),
                session.getStartAt(), session.getEndAt(), session.getTimeZone(), session.getStatus(),
                session.getCreatedAt(), session.getUpdatedAt());
    }
}
