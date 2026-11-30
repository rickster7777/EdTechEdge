package com.edtech.bookingservice.service;

import com.edtech.bookingservice.domain.Booking;
import com.edtech.bookingservice.domain.BookingResult;
import com.edtech.bookingservice.domain.BookingStatus;
import com.edtech.bookingservice.domain.BookingWorkflowStart;
import com.edtech.bookingservice.domain.IdempotencyRecord;
import com.edtech.bookingservice.dto.ApiError;
import com.edtech.bookingservice.dto.BookingResponse;
import com.edtech.bookingservice.dto.CreateBookingRequest;
import com.edtech.bookingservice.repository.BookingRepository;
import com.edtech.bookingservice.repository.IdempotencyRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BookingTransactionService {

    private static final List<BookingStatus> ACTIVE_STATUSES =
            List.of(BookingStatus.PENDING, BookingStatus.CONFIRMED);

    private final BookingRepository bookingRepository;
    private final IdempotencyRepository idempotencyRepository;
    private final ObjectMapper objectMapper;
    private final JdbcTemplate jdbcTemplate;
    private final BookingOutboxService outboxService;
    private final int maxActiveBookings;

    public BookingTransactionService(BookingRepository bookingRepository,
                                    IdempotencyRepository idempotencyRepository,
                                    ObjectMapper objectMapper,
                                    JdbcTemplate jdbcTemplate,
                                    BookingOutboxService outboxService,
                                    @Value("${app.booking.max-active-bookings:3}") int maxActiveBookings) {
        this.bookingRepository = bookingRepository;
        this.idempotencyRepository = idempotencyRepository;
        this.objectMapper = objectMapper;
        this.jdbcTemplate = jdbcTemplate;
        this.outboxService = outboxService;
        this.maxActiveBookings = maxActiveBookings;
    }

    @Transactional
    public BookingWorkflowStart start(UUID studentId, String idempotencyKey, String requestHash,
                                      CreateBookingRequest request) {
        lockStudent(studentId);
        var existing = idempotencyRepository.findByCallerIdAndIdempotencyKey(studentId, idempotencyKey);
        if (existing.isPresent()) {
            IdempotencyRecord record = existing.get();
            if (!record.getRequestHash().equals(requestHash)) {
                return completedError(HttpStatus.CONFLICT, "IDEMPOTENCY_KEY_REUSED",
                        "Idempotency-Key was already used with a different request");
            }
            if (record.getBookingId() == null) {
                return new BookingWorkflowStart(
                        new BookingResult(record.getResponseStatus(), record.getResponseBody()), null, false);
            }
            Booking booking = bookingRepository.findById(record.getBookingId())
                    .orElseThrow(() -> new IllegalStateException("Idempotency record references a missing booking"));
            if (booking.getStatus() == BookingStatus.PENDING) {
                return new BookingWorkflowStart(
                        new BookingResult(HttpStatus.ACCEPTED.value(), writeJson(toResponse(booking))),
                        booking.getId(), true);
            }
            return new BookingWorkflowStart(
                    new BookingResult(record.getResponseStatus(), record.getResponseBody()),
                    booking.getId(), false);
        }

        if (bookingRepository.existsBySessionIdAndStudentIdAndStatusIn(
                request.sessionId(), studentId, ACTIVE_STATUSES)) {
            return saveError(studentId, idempotencyKey, requestHash, HttpStatus.CONFLICT,
                    "ALREADY_BOOKED", "An active booking already exists for this session");
        }
        if (bookingRepository.countByStudentIdAndStatusIn(studentId, ACTIVE_STATUSES) >= maxActiveBookings) {
            return saveError(studentId, idempotencyKey, requestHash, HttpStatus.CONFLICT,
                    "ACTIVE_BOOKING_LIMIT_REACHED", "Student has reached the active booking limit");
        }

        Booking booking = bookingRepository.saveAndFlush(new Booking(
                request.sessionId(), studentId, null, UUID.randomUUID().toString()));
        BookingResponse response = toResponse(booking);
        String body = writeJson(response);
        idempotencyRepository.saveAndFlush(new IdempotencyRecord(studentId, idempotencyKey,
                requestHash, booking.getId(), HttpStatus.ACCEPTED.value(), body));
        return new BookingWorkflowStart(
                new BookingResult(HttpStatus.ACCEPTED.value(), body), booking.getId(), true);
    }

    @Transactional(readOnly = true)
    public Booking getBookingForWorkflow(UUID bookingId) {
        return bookingRepository.findById(bookingId)
                .orElseThrow(() -> new IllegalStateException("Pending booking was not found"));
    }

    @Transactional
    public BookingResult updateReservation(UUID bookingId, UUID teacherId, UUID reservationId, Instant expiresAt) {
        Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new IllegalStateException("Booking was not found"));
        if (booking.getStatus() != BookingStatus.PENDING) {
            return resultFor(bookingId);
        }
        booking.setTeacherId(teacherId);
        booking.setReservation(reservationId, expiresAt);
        bookingRepository.save(booking);
        return updatePendingResult(booking);
    }

    @Transactional
    public BookingResult confirm(UUID bookingId) {
        Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new IllegalStateException("Booking was not found"));
        if (booking.getStatus() == BookingStatus.CONFIRMED) {
            return resultFor(bookingId);
        }
        if (booking.getStatus() != BookingStatus.PENDING) {
            return resultFor(bookingId);
        }
        booking.confirm();
        bookingRepository.save(booking);
        outboxService.record(booking, "BookingConfirmed");
        BookingResult result = new BookingResult(HttpStatus.CREATED.value(), writeJson(toResponse(booking)));
        updateIdempotency(bookingId, result);
        return result;
    }

    @Transactional
    public BookingResult fail(UUID bookingId, boolean expired, String code, String message) {
        Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new IllegalStateException("Booking was not found"));
        if (booking.getStatus() != BookingStatus.PENDING) {
            return resultFor(bookingId);
        }
        if (expired) {
            booking.expire();
        } else {
            booking.cancel();
        }
        bookingRepository.save(booking);
        outboxService.record(booking, expired ? "BookingExpired" : "BookingCancelled");
        BookingResult result = error(HttpStatus.CONFLICT, code, message);
        updateIdempotency(bookingId, result);
        return result;
    }

    @Transactional
    public BookingResult markPending(UUID bookingId) {
        Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new IllegalStateException("Booking was not found"));
        if (booking.getStatus() != BookingStatus.PENDING) {
            return resultFor(bookingId);
        }
        booking.touch();
        bookingRepository.save(booking);
        BookingResult result = new BookingResult(HttpStatus.ACCEPTED.value(), writeJson(toResponse(booking)));
        updateIdempotency(bookingId, result);
        return result;
    }

    @Transactional
    public BookingResponse cancel(UUID bookingId) {
        Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new IllegalStateException("Booking was not found"));
        if (booking.getStatus() != BookingStatus.CANCELLED) {
            booking.cancel();
            bookingRepository.save(booking);
            outboxService.record(booking, "BookingCancelled");
        }
        return toResponse(booking);
    }

    @Transactional
    public void cancelForSession(UUID sessionId) {
        List<Booking> activeBookings = bookingRepository.findBySessionIdAndStatusInForUpdate(
                sessionId, ACTIVE_STATUSES);
        for (Booking booking : activeBookings) {
            if (booking.getStatus() != BookingStatus.CANCELLED) {
                booking.cancel();
                bookingRepository.save(booking);
                outboxService.record(booking, "BookingCancelled");
            }
        }
    }

    private BookingWorkflowStart saveError(UUID studentId, String key, String requestHash,
                                           HttpStatus status, String code, String message) {
        BookingResult result = error(status, code, message);
        idempotencyRepository.saveAndFlush(new IdempotencyRecord(
                studentId, key, requestHash, status.value(), result.body()));
        return new BookingWorkflowStart(result, null, false);
    }

    private BookingWorkflowStart completedError(HttpStatus status, String code, String message) {
        return new BookingWorkflowStart(error(status, code, message), null, false);
    }

    private void lockStudent(UUID studentId) {
        String databaseProduct = jdbcTemplate.execute(
                (ConnectionCallback<String>) connection -> connection.getMetaData().getDatabaseProductName());
        String insertSql = "H2".equalsIgnoreCase(databaseProduct)
                ? "merge into student_booking_locks (student_id) key (student_id) values (?)"
                : "insert into student_booking_locks (student_id) values (?) on conflict (student_id) do nothing";
        jdbcTemplate.update(insertSql, studentId);
        jdbcTemplate.queryForObject("select student_id from student_booking_locks "
                + "where student_id = ? for update", UUID.class, studentId);
    }

    private BookingResult updatePendingResult(Booking booking) {
        BookingResult result = new BookingResult(HttpStatus.ACCEPTED.value(), writeJson(toResponse(booking)));
        updateIdempotency(booking.getId(), result);
        return result;
    }

    private void updateIdempotency(UUID bookingId, BookingResult result) {
        IdempotencyRecord record = idempotencyRepository.findByBookingId(bookingId)
                .orElseThrow(() -> new IllegalStateException("Booking has no idempotency record"));
        record.updateResponse(result.status(), result.body());
        idempotencyRepository.save(record);
    }

    private BookingResult resultFor(UUID bookingId) {
        IdempotencyRecord record = idempotencyRepository.findByBookingId(bookingId)
                .orElseThrow(() -> new IllegalStateException("Booking has no idempotency record"));
        return new BookingResult(record.getResponseStatus(), record.getResponseBody());
    }

    private BookingResult error(HttpStatus status, String code, String message) {
        try {
            return new BookingResult(status.value(), objectMapper.writeValueAsString(
                    new ApiError(code, message, Instant.now())));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialize booking error", exception);
        }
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
                booking.getTeacherId(), booking.getReservationId(), booking.getExpiresAt(),
                booking.getStatus(), booking.getCreatedAt(), booking.getUpdatedAt());
    }
}
