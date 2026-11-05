package com.edtech.bookingservice.service;

import com.edtech.bookingservice.domain.Booking;
import com.edtech.bookingservice.domain.BookingStatus;
import com.edtech.bookingservice.dto.BookingResponse;
import com.edtech.bookingservice.exception.BookingNotFoundException;
import com.edtech.bookingservice.repository.BookableSessionRepository;
import com.edtech.bookingservice.repository.BookingRepository;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BookingCancellationService {

    private final BookingRepository bookingRepository;
    private final BookableSessionRepository sessionRepository;

    public BookingCancellationService(BookingRepository bookingRepository,
                                      BookableSessionRepository sessionRepository) {
        this.bookingRepository = bookingRepository;
        this.sessionRepository = sessionRepository;
    }

    @Transactional
    public BookingResponse cancel(UUID studentId, UUID bookingId) {
        Booking booking = bookingRepository.findByIdAndStudentIdForUpdate(bookingId, studentId)
                .orElseThrow(() -> new BookingNotFoundException("Booking not found"));
        if (booking.getStatus() == BookingStatus.CONFIRMED) {
            if (sessionRepository.releaseSeat(booking.getSessionId()) != 1) {
                throw new IllegalStateException("Unable to release the booking seat");
            }
            booking.cancel();
            bookingRepository.save(booking);
        }
        return new BookingResponse(booking.getId(), booking.getSessionId(), booking.getStudentId(),
                booking.getStatus(), booking.getCreatedAt(), booking.getUpdatedAt());
    }
}