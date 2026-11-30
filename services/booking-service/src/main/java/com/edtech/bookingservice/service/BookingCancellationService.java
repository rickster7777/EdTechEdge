package com.edtech.bookingservice.service;

import com.edtech.bookingservice.domain.Booking;
import com.edtech.bookingservice.domain.BookingStatus;
import com.edtech.bookingservice.dto.BookingResponse;
import com.edtech.bookingservice.exception.BookingDependencyException;
import com.edtech.bookingservice.exception.BookingConflictException;
import com.edtech.bookingservice.exception.BookingNotFoundException;
import com.edtech.bookingservice.repository.BookingRepository;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;

@Service
public class BookingCancellationService {

    private final BookingRepository bookingRepository;
    private final SessionServiceClient sessionServiceClient;
    private final BookingTransactionService transactionService;

    public BookingCancellationService(BookingRepository bookingRepository,
                                      SessionServiceClient sessionServiceClient,
                                      BookingTransactionService transactionService) {
        this.bookingRepository = bookingRepository;
        this.sessionServiceClient = sessionServiceClient;
        this.transactionService = transactionService;
    }

    public BookingResponse cancel(UUID studentId, UUID bookingId) {
        Booking booking = bookingRepository.findByIdAndStudentId(bookingId, studentId)
                .orElseThrow(() -> new BookingNotFoundException("Booking not found"));
        if (booking.getStatus() == BookingStatus.PENDING) {
            throw new BookingConflictException("Pending bookings cannot be cancelled while reservation is in progress");
        }
        if (booking.getStatus() != BookingStatus.CANCELLED && booking.getReservationId() != null) {
            try {
                sessionServiceClient.release(booking.getReservationId());
            } catch (RestClientException exception) {
                throw new BookingDependencyException("Session Service could not release the reserved seat", exception);
            }
        }
        return transactionService.cancel(bookingId);
    }
}
