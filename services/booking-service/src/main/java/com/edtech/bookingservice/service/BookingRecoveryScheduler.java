package com.edtech.bookingservice.service;

import com.edtech.bookingservice.domain.BookingStatus;
import com.edtech.bookingservice.repository.BookingRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class BookingRecoveryScheduler {

    private final BookingRepository bookingRepository;
    private final BookingCommandService commandService;

    public BookingRecoveryScheduler(BookingRepository bookingRepository, BookingCommandService commandService) {
        this.bookingRepository = bookingRepository;
        this.commandService = commandService;
    }

    @Scheduled(fixedDelayString = "${app.booking.pending-retry-interval:30000}")
    public void recoverPendingBookings() {
        bookingRepository.findTop10ByStatusOrderByUpdatedAtAsc(BookingStatus.PENDING)
                .forEach(booking -> commandService.resume(booking.getId()));
    }
}
