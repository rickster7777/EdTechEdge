package com.edtech.sessionservice.service;

import com.edtech.sessionservice.domain.ReservationStatus;
import com.edtech.sessionservice.domain.SeatReservation;
import com.edtech.sessionservice.domain.SessionStatus;
import com.edtech.sessionservice.domain.TeachingSession;
import com.edtech.sessionservice.dto.ReservationRequest;
import com.edtech.sessionservice.dto.ReservationResponse;
import com.edtech.sessionservice.exception.SessionConflictException;
import com.edtech.sessionservice.exception.SessionNotFoundException;
import com.edtech.sessionservice.repository.SeatReservationRepository;
import com.edtech.sessionservice.repository.SessionRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SessionReservationTransactionService {

    private static final List<ReservationStatus> ACTIVE_STATUSES =
            List.of(ReservationStatus.HELD, ReservationStatus.CONFIRMED);

    private final SeatReservationRepository reservationRepository;
    private final SessionRepository sessionRepository;
    private final ReservationOutboxService outboxService;
    private final Duration holdDuration;

    public SessionReservationTransactionService(
            SeatReservationRepository reservationRepository,
            SessionRepository sessionRepository,
            ReservationOutboxService outboxService,
            @Value("${app.reservation.hold-duration:PT5M}") Duration holdDuration) {
        this.reservationRepository = reservationRepository;
        this.sessionRepository = sessionRepository;
        this.outboxService = outboxService;
        this.holdDuration = holdDuration;
    }

    @Transactional
    public ReservationResponse reserve(ReservationRequest request) {
        var existing = reservationRepository.findByReservationRequestId(request.reservationRequestId());
        if (existing.isPresent()) {
            return existingResponse(existing.get(), request);
        }
        TeachingSession session = sessionRepository.findById(request.sessionId())
                .orElseThrow(() -> new SessionNotFoundException(request.sessionId()));
        Instant now = Instant.now();
        if (session.getStatus() != SessionStatus.PUBLISHED || !session.getStartAt().isAfter(now)) {
            throw new SessionConflictException("Session is not available for reservation");
        }
        if (sessionRepository.claimSeat(session.getId(), now) == 0) {
            var concurrentRetry = reservationRepository.findByReservationRequestId(request.reservationRequestId());
            if (concurrentRetry.isPresent()) {
                return existingResponse(concurrentRetry.get(), request);
            }
            throw new SessionConflictException("Session has no available seats");
        }
        SeatReservation reservation = reservationRepository.saveAndFlush(new SeatReservation(
                request.reservationRequestId(), request.bookingId(), request.sessionId(),
                request.studentId(), now.plus(holdDuration)));
        outboxService.record(reservation, "SeatReserved");
        return toResponse(reservation);
    }

    @Transactional(readOnly = true)
    public ReservationResponse findByRequestId(String requestId) {
        return findOptionalByRequestId(requestId)
                .orElseThrow(() -> new SessionConflictException("Reservation request was not found"));
    }

    @Transactional(readOnly = true)
    public Optional<ReservationResponse> findOptionalByRequestId(String requestId) {
        return reservationRepository.findByReservationRequestId(requestId)
                .map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public Optional<ReservationResponse> findOptionalByRequestId(String requestId, ReservationRequest request) {
        return reservationRepository.findByReservationRequestId(requestId)
                .map(reservation -> existingResponse(reservation, request));
    }

    @Transactional
    public ReservationResponse confirm(UUID reservationId) {
        SeatReservation snapshot = reservationRepository.findById(reservationId)
                .orElseThrow(() -> new SessionConflictException("Reservation was not found"));
        TeachingSession session = sessionRepository.findByIdForUpdate(snapshot.getSessionId())
                .orElseThrow(() -> new SessionNotFoundException(snapshot.getSessionId()));
        SeatReservation reservation = getForUpdate(reservationId);
        if (reservation.getStatus() == ReservationStatus.CONFIRMED) {
            return toResponse(reservation);
        }
        if (reservation.getStatus() != ReservationStatus.HELD
                || !reservation.getExpiresAt().isAfter(Instant.now())) {
            throw new SessionConflictException("Reservation is no longer active");
        }
        if (session.getStatus() != SessionStatus.PUBLISHED || !session.getStartAt().isAfter(Instant.now())) {
            throw new SessionConflictException("Session is not available for confirmation");
        }
        reservation.confirm();
        reservationRepository.save(reservation);
        outboxService.record(reservation, "SeatReservationConfirmed");
        return toResponse(reservation);
    }

    @Transactional
    public ReservationResponse release(UUID reservationId) {
        SeatReservation snapshot = reservationRepository.findById(reservationId)
                .orElseThrow(() -> new SessionConflictException("Reservation was not found"));
        sessionRepository.findByIdForUpdate(snapshot.getSessionId())
                .orElseThrow(() -> new SessionNotFoundException(snapshot.getSessionId()));
        SeatReservation reservation = getForUpdate(reservationId);
        if (reservation.getStatus() == ReservationStatus.HELD
                || reservation.getStatus() == ReservationStatus.CONFIRMED) {
            releaseSeat(reservation);
            reservation.release(ReservationStatus.RELEASED);
            reservationRepository.save(reservation);
            outboxService.record(reservation, "SeatReservationReleased");
        }
        return toResponse(reservation);
    }

    @Transactional
    public void expire(UUID reservationId, Instant now) {
        var snapshot = reservationRepository.findById(reservationId);
        if (snapshot.isEmpty()) {
            return;
        }
        var session = sessionRepository.findByIdForUpdate(snapshot.get().getSessionId());
        if (session.isEmpty()) {
            return;
        }
        var lockedReservation = reservationRepository.findByIdForUpdate(reservationId);
        if (lockedReservation.isEmpty()) {
            return;
        }
        SeatReservation reservation = lockedReservation.get();
        if (reservation.getStatus() == ReservationStatus.HELD && !reservation.getExpiresAt().isAfter(now)) {
            releaseSeat(reservation);
            reservation.release(ReservationStatus.EXPIRED);
            reservationRepository.save(reservation);
            outboxService.record(reservation, "SeatReservationExpired");
        }
    }

    @Transactional
    public void releaseHoldsForSession(UUID sessionId) {
        List<SeatReservation> holds = reservationRepository.findBySessionIdAndStatusInForUpdate(
                sessionId, List.of(ReservationStatus.HELD));
        for (SeatReservation reservation : holds) {
            releaseSeat(reservation);
            reservation.release(ReservationStatus.RELEASED);
            reservationRepository.save(reservation);
            outboxService.record(reservation, "SeatReservationReleased");
        }
    }

    @Transactional
    public void releaseAllForCancelledSession(UUID sessionId) {
        List<SeatReservation> active = reservationRepository.findBySessionIdAndStatusInForUpdate(
                sessionId, ACTIVE_STATUSES);
        for (SeatReservation reservation : active) {
            reservation.release(ReservationStatus.RELEASED);
            reservationRepository.save(reservation);
            outboxService.record(reservation, "SeatReservationReleased");
        }
        sessionRepository.resetAvailability(sessionId, Instant.now());
    }

    private void releaseSeat(SeatReservation reservation) {
        if (sessionRepository.restoreSeat(reservation.getSessionId(), Instant.now()) == 0) {
            throw new IllegalStateException("Unable to restore the reserved seat");
        }
    }

    private SeatReservation getForUpdate(UUID id) {
        return reservationRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new SessionConflictException("Reservation was not found"));
    }

    private ReservationResponse existingResponse(SeatReservation reservation, ReservationRequest request) {
        if (!reservation.getBookingId().equals(request.bookingId())
                || !reservation.getSessionId().equals(request.sessionId())
                || !reservation.getStudentId().equals(request.studentId())) {
            throw new SessionConflictException("Reservation request ID is already used for a different request");
        }
        return toResponse(reservation);
    }

    private ReservationResponse toResponse(SeatReservation reservation) {
        return new ReservationResponse(reservation.getId(), reservation.getReservationRequestId(),
                reservation.getBookingId(), reservation.getSessionId(), reservation.getStudentId(),
                reservation.getStatus(), reservation.getExpiresAt());
    }
}
