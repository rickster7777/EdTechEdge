package com.edtech.sessionservice.service;

import com.edtech.sessionservice.domain.ReservationStatus;
import com.edtech.sessionservice.repository.SeatReservationRepository;
import java.time.Instant;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ReservationExpiryScheduler {

    private final SeatReservationRepository reservationRepository;
    private final SessionReservationService reservationService;

    public ReservationExpiryScheduler(SeatReservationRepository reservationRepository,
                                      SessionReservationService reservationService) {
        this.reservationRepository = reservationRepository;
        this.reservationService = reservationService;
    }

    @Scheduled(fixedDelayString = "${app.reservation.expiry-poll-interval:1000}")
    public void expireReservations() {
        Instant now = Instant.now();
        reservationRepository.findTop100ByStatusAndExpiresAtLessThanEqualOrderByExpiresAtAsc(
                        ReservationStatus.HELD, now)
                .forEach(reservation -> reservationService.expire(reservation.getId(), now));
    }
}
