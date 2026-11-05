package com.edtech.bookingservice.service;

import com.edtech.bookingservice.domain.BookableSession;
import com.edtech.bookingservice.domain.Booking;
import com.edtech.bookingservice.domain.BookingResult;
import com.edtech.bookingservice.domain.IdempotencyRecord;
import com.edtech.bookingservice.domain.InventoryStatus;
import com.edtech.bookingservice.dto.ApiError;
import com.edtech.bookingservice.dto.BookingResponse;
import com.edtech.bookingservice.dto.CreateBookingRequest;
import com.edtech.bookingservice.repository.BookableSessionRepository;
import com.edtech.bookingservice.repository.BookingRepository;
import com.edtech.bookingservice.repository.IdempotencyRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BookingTransactionService {

    private final BookableSessionRepository sessionRepository;
    private final BookingRepository bookingRepository;
    private final IdempotencyRepository idempotencyRepository;
    private final ObjectMapper objectMapper;

    public BookingTransactionService(BookableSessionRepository sessionRepository,
                                     BookingRepository bookingRepository,
                                     IdempotencyRepository idempotencyRepository,
                                     ObjectMapper objectMapper) {
        this.sessionRepository = sessionRepository;
        this.bookingRepository = bookingRepository;
        this.idempotencyRepository = idempotencyRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public BookingResult create(UUID studentId, String idempotencyKey, String requestHash,
                                CreateBookingRequest request) {
        var existing = idempotencyRepository.findByCallerIdAndIdempotencyKey(studentId, idempotencyKey);
        if (existing.isPresent()) {
            IdempotencyRecord record = existing.get();
            if (!record.getRequestHash().equals(requestHash)) {
                return error(HttpStatus.CONFLICT, "IDEMPOTENCY_KEY_REUSED",
                        "Idempotency-Key was already used with a different request");
            }
            return new BookingResult(record.getResponseStatus(), record.getResponseBody());
        }

        BookableSession session = sessionRepository.findById(request.sessionId()).orElse(null);
        if (session == null) {
            return saveResult(studentId, idempotencyKey, requestHash,
                    error(HttpStatus.NOT_FOUND, "SESSION_NOT_FOUND", "Session is not available"));
        }
        if (session.getStatus() != InventoryStatus.PUBLISHED || !session.getStartAt().isAfter(Instant.now())) {
            return saveResult(studentId, idempotencyKey, requestHash,
                    error(HttpStatus.CONFLICT, "SESSION_NOT_BOOKABLE", "Session is not open for booking"));
        }
        if (bookingRepository.existsBySessionIdAndStudentId(request.sessionId(), studentId)) {
            return saveResult(studentId, idempotencyKey, requestHash,
                    error(HttpStatus.CONFLICT, "ALREADY_BOOKED", "A booking already exists for this session"));
        }

        if (sessionRepository.claimSeat(request.sessionId()) != 1) {
            return saveResult(studentId, idempotencyKey, requestHash,
                    error(HttpStatus.CONFLICT, "SESSION_FULL", "No seats are available for this session"));
        }

        Booking booking = bookingRepository.saveAndFlush(new Booking(request.sessionId(), studentId));
        BookingResponse response = toResponse(booking);
        return saveResult(studentId, idempotencyKey, requestHash,
                new BookingResult(HttpStatus.CREATED.value(), writeJson(response)));
    }

    private BookingResult saveResult(UUID studentId, String key, String requestHash, BookingResult result) {
        idempotencyRepository.saveAndFlush(new IdempotencyRecord(
                studentId, key, requestHash, result.status(), result.body()));
        return result;
    }

    private BookingResult error(HttpStatus status, String code, String message) {
        return new BookingResult(status.value(), writeJson(new ApiError(code, message, Instant.now())));
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialize booking response", exception);
        }
    }

    private BookingResponse toResponse(Booking booking) {
        return new BookingResponse(booking.getId(), booking.getSessionId(), booking.getStudentId(),
                booking.getStatus(), booking.getCreatedAt(), booking.getUpdatedAt());
    }
}