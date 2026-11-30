package com.edtech.sessionservice.service;

import com.edtech.sessionservice.dto.ReservationRequest;
import com.edtech.sessionservice.dto.ReservationResponse;
import java.time.Instant;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

@Service
public class SessionReservationService {

    private final SessionReservationTransactionService transactionService;

    public SessionReservationService(SessionReservationTransactionService transactionService) {
        this.transactionService = transactionService;
    }

    public ReservationResponse reserve(ReservationRequest request) {
        try {
            return transactionService.reserve(request);
        } catch (DataIntegrityViolationException exception) {
            return transactionService.findOptionalByRequestId(request.reservationRequestId(), request)
                    .orElseThrow(() -> exception);
        }
    }

    public ReservationResponse findByRequestId(String requestId) {
        return transactionService.findByRequestId(requestId);
    }

    public ReservationResponse confirm(UUID reservationId) {
        return transactionService.confirm(reservationId);
    }

    public ReservationResponse release(UUID reservationId) {
        return transactionService.release(reservationId);
    }

    public void expire(UUID reservationId, Instant now) {
        transactionService.expire(reservationId, now);
    }

    public void releaseHoldsForSession(UUID sessionId) {
        transactionService.releaseHoldsForSession(sessionId);
    }

    public void releaseAllForCancelledSession(UUID sessionId) {
        transactionService.releaseAllForCancelledSession(sessionId);
    }
}
