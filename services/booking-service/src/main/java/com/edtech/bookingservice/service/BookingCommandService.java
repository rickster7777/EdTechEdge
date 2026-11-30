package com.edtech.bookingservice.service;

import com.edtech.bookingservice.domain.Booking;
import com.edtech.bookingservice.domain.BookingResult;
import com.edtech.bookingservice.domain.BookingWorkflowStart;
import com.edtech.bookingservice.dto.ApiError;
import com.edtech.bookingservice.dto.CreateBookingRequest;
import com.edtech.bookingservice.dto.ReservationRequest;
import com.edtech.bookingservice.dto.ReservationResponse;
import com.edtech.bookingservice.dto.SessionCatalogResponse;
import com.edtech.bookingservice.dto.UserProfileResponse;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestClientException;

@Service
public class BookingCommandService {

    private final BookingTransactionService transactionService;
    private final SessionServiceClient sessionServiceClient;
    private final UserServiceClient userServiceClient;
    private final ObjectMapper objectMapper;

    public BookingCommandService(BookingTransactionService transactionService,
                                SessionServiceClient sessionServiceClient,
                                UserServiceClient userServiceClient,
                                ObjectMapper objectMapper) {
        this.transactionService = transactionService;
        this.sessionServiceClient = sessionServiceClient;
        this.userServiceClient = userServiceClient;
        this.objectMapper = objectMapper;
    }

    public BookingResult create(UUID studentId, String idempotencyKey, CreateBookingRequest request) {
        if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > 200) {
            return error(HttpStatus.BAD_REQUEST, "INVALID_IDEMPOTENCY_KEY",
                    "Idempotency-Key must contain 1 to 200 non-whitespace characters");
        }

        try {
            UserProfileResponse profile = userServiceClient.getUser(studentId);
            if (!"STUDENT".equals(profile.userType()) || !"ACTIVE".equals(profile.status())) {
                return error(HttpStatus.FORBIDDEN, "STUDENT_PROFILE_REQUIRED",
                        "An active student profile is required to create a booking");
            }
        } catch (RestClientResponseException exception) {
            if (exception.getStatusCode().value() == HttpStatus.NOT_FOUND.value()) {
                return error(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "Student profile was not found");
            }
            return dependencyUnavailable();
        } catch (RestClientException exception) {
            return dependencyUnavailable();
        }

        BookingWorkflowStart workflow = transactionService.start(
                studentId, idempotencyKey, hash(request.sessionId().toString()), request);
        if (!workflow.continueWorkflow()) {
            return workflow.result();
        }
        return resume(workflow.bookingId());
    }

    public BookingResult resume(UUID bookingId) {
        Booking booking = transactionService.getBookingForWorkflow(bookingId);
        SessionCatalogResponse session;
        try {
            session = sessionServiceClient.getSession(booking.getSessionId());
            if (!"PUBLISHED".equals(session.status())) {
                return transactionService.fail(bookingId, false, "SESSION_NOT_BOOKABLE",
                        "Session is not open for booking");
            }
            ReservationResponse reservation = sessionServiceClient.reserve(new ReservationRequest(
                    booking.getReservationRequestId(), booking.getId(), booking.getSessionId(), booking.getStudentId()));
            if ("EXPIRED".equals(reservation.status()) || "RELEASED".equals(reservation.status())) {
                return transactionService.fail(bookingId, true, "RESERVATION_EXPIRED",
                        "The seat reservation is no longer active");
            }
            transactionService.updateReservation(bookingId, session.teacherId(),
                    reservation.reservationId(), reservation.expiresAt());
            if ("HELD".equals(reservation.status())) {
                reservation = sessionServiceClient.confirm(reservation.reservationId());
            }
            if (!"CONFIRMED".equals(reservation.status())) {
                return transactionService.markPending(bookingId);
            }
            return transactionService.confirm(bookingId);
        } catch (RestClientResponseException exception) {
            if (exception.getStatusCode().is5xxServerError()) {
                return transactionService.markPending(bookingId);
            }
            if (exception.getStatusCode().value() == HttpStatus.CONFLICT.value()) {
                boolean reservationWasHeld = transactionService.getBookingForWorkflow(bookingId)
                        .getReservationId() != null;
                return transactionService.fail(bookingId, reservationWasHeld, "RESERVATION_UNAVAILABLE",
                        "The session reservation could not be completed");
            }
            if (exception.getStatusCode().value() == HttpStatus.NOT_FOUND.value()) {
                return transactionService.fail(bookingId, false, "SESSION_NOT_FOUND",
                        "Session is not available");
            }
            return transactionService.fail(bookingId, false, "RESERVATION_REJECTED",
                    "Session Service rejected the reservation");
        } catch (RestClientException exception) {
            return transactionService.markPending(bookingId);
        }
    }

    private String hash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private BookingResult dependencyUnavailable() {
        return error(HttpStatus.SERVICE_UNAVAILABLE, "DEPENDENCY_UNAVAILABLE",
                "A required service is temporarily unavailable");
    }

    private BookingResult error(HttpStatus status, String code, String message) {
        try {
            return new BookingResult(status.value(), objectMapper.writeValueAsString(
                    new ApiError(code, message, Instant.now())));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialize booking error", exception);
        }
    }
}
