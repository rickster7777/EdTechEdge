package com.edtech.bookingservice.service;

import com.edtech.bookingservice.domain.BookingResult;
import com.edtech.bookingservice.dto.ApiError;
import com.edtech.bookingservice.dto.CreateBookingRequest;
import com.edtech.bookingservice.repository.BookingRepository;
import com.edtech.bookingservice.repository.IdempotencyRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class BookingCommandService {

    private final BookingTransactionService transactionService;
    private final IdempotencyRepository idempotencyRepository;
    private final BookingRepository bookingRepository;
    private final ObjectMapper objectMapper;

    public BookingCommandService(BookingTransactionService transactionService,
                                 IdempotencyRepository idempotencyRepository,
                                 BookingRepository bookingRepository,
                                 ObjectMapper objectMapper) {
        this.transactionService = transactionService;
        this.idempotencyRepository = idempotencyRepository;
        this.bookingRepository = bookingRepository;
        this.objectMapper = objectMapper;
    }

    public BookingResult create(UUID studentId, String idempotencyKey, CreateBookingRequest request) {
        if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > 200) {
            return error(HttpStatus.BAD_REQUEST, "INVALID_IDEMPOTENCY_KEY",
                    "Idempotency-Key must contain 1 to 200 non-whitespace characters");
        }

        String requestHash = hash(request.sessionId().toString());
        try {
            return transactionService.create(studentId, idempotencyKey, requestHash, request);
        } catch (DataIntegrityViolationException exception) {
            var replay = idempotencyRepository.findByCallerIdAndIdempotencyKey(studentId, idempotencyKey);
            if (replay.isPresent()) {
                var record = replay.get();
                if (!record.getRequestHash().equals(requestHash)) {
                    return error(HttpStatus.CONFLICT, "IDEMPOTENCY_KEY_REUSED",
                            "Idempotency-Key was already used with a different request");
                }
                return new BookingResult(record.getResponseStatus(), record.getResponseBody());
            }
            if (bookingRepository.existsBySessionIdAndStudentId(request.sessionId(), studentId)) {
                return error(HttpStatus.CONFLICT, "ALREADY_BOOKED",
                        "A booking already exists for this session");
            }
            throw exception;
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

    private BookingResult error(HttpStatus status, String code, String message) {
        try {
            return new BookingResult(status.value(), objectMapper.writeValueAsString(
                    new ApiError(code, message, Instant.now())));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialize booking error", exception);
        }
    }
}