package com.edtech.bookingservice.service;

import com.edtech.bookingservice.domain.Booking;
import com.edtech.bookingservice.dto.SessionCatalogResponse;
import com.edtech.bookingservice.dto.BookingResponse;
import com.edtech.bookingservice.exception.BookingNotFoundException;
import com.edtech.bookingservice.repository.BookingRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClientResponseException;

@Service
public class BookingQueryService {

    private final BookingRepository bookingRepository;
    private final SessionServiceClient sessionServiceClient;

    public BookingQueryService(BookingRepository bookingRepository, SessionServiceClient sessionServiceClient) {
        this.bookingRepository = bookingRepository;
        this.sessionServiceClient = sessionServiceClient;
    }

    public List<SessionCatalogResponse> listSessions() {
        return sessionServiceClient.listSessions();
    }

    public SessionCatalogResponse getSession(UUID sessionId) {
        try {
            return sessionServiceClient.getSession(sessionId);
        } catch (RestClientResponseException exception) {
            if (exception.getStatusCode().value() == 404) {
                throw new BookingNotFoundException("Session not found");
            }
            throw exception;
        }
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
                booking.getTeacherId(), booking.getReservationId(), booking.getExpiresAt(),
                booking.getStatus(), booking.getCreatedAt(), booking.getUpdatedAt());
    }
}