package com.edtech.bookingservice.service;

import com.edtech.bookingservice.domain.Booking;
import com.edtech.bookingservice.domain.BookableSession;
import com.edtech.bookingservice.domain.InventoryStatus;
import com.edtech.bookingservice.dto.BookableSessionResponse;
import com.edtech.bookingservice.dto.BookingResponse;
import com.edtech.bookingservice.exception.BookingNotFoundException;
import com.edtech.bookingservice.repository.BookableSessionRepository;
import com.edtech.bookingservice.repository.BookingRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BookingQueryService {

    private final BookingRepository bookingRepository;
    private final BookableSessionRepository sessionRepository;

    public BookingQueryService(BookingRepository bookingRepository, BookableSessionRepository sessionRepository) {
        this.bookingRepository = bookingRepository;
        this.sessionRepository = sessionRepository;
    }

    @Transactional(readOnly = true)
    public List<BookableSessionResponse> listSessions() {
        return sessionRepository.findAvailable(InventoryStatus.PUBLISHED, Instant.now())
                .stream().map(BookableSessionResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public BookableSessionResponse getSession(UUID sessionId) {
        BookableSession session = sessionRepository.findById(sessionId)
                .filter(item -> item.getStatus() == InventoryStatus.PUBLISHED)
                .orElseThrow(() -> new BookingNotFoundException("Session not found"));
        return BookableSessionResponse.from(session);
    }

    @Transactional(readOnly = true)
    public BookingResponse getBooking(UUID studentId, UUID bookingId) {
        return bookingRepository.findByIdAndStudentId(bookingId, studentId).map(this::toResponse)
                .orElseThrow(() -> new BookingNotFoundException("Booking not found"));
    }

    @Transactional(readOnly = true)
    public List<BookingResponse> getBookings(UUID studentId) {
        return bookingRepository.findByStudentIdOrderByCreatedAtDesc(studentId).stream().map(this::toResponse).toList();
    }

    private BookingResponse toResponse(Booking booking) {
        return new BookingResponse(booking.getId(), booking.getSessionId(), booking.getStudentId(),
                booking.getStatus(), booking.getCreatedAt(), booking.getUpdatedAt());
    }
}