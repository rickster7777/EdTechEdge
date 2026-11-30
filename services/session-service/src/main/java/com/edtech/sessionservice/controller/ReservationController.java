package com.edtech.sessionservice.controller;

import com.edtech.sessionservice.dto.ReservationRequest;
import com.edtech.sessionservice.dto.ReservationResponse;
import com.edtech.sessionservice.service.SessionReservationService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping({"/internal/reservations", "/api/v1/internal/reservations"})
public class ReservationController {

    private final SessionReservationService reservationService;

    public ReservationController(SessionReservationService reservationService) {
        this.reservationService = reservationService;
    }

    @PostMapping
    public ResponseEntity<ReservationResponse> reserve(@Valid @RequestBody ReservationRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(reservationService.reserve(request));
    }

    @GetMapping("/by-request/{requestId}")
    public ReservationResponse findByRequestId(@PathVariable String requestId) {
        return reservationService.findByRequestId(requestId);
    }

    @PostMapping("/{reservationId}/confirm")
    public ReservationResponse confirm(@PathVariable UUID reservationId) {
        return reservationService.confirm(reservationId);
    }

    @PostMapping("/{reservationId}/release")
    public ReservationResponse release(@PathVariable UUID reservationId) {
        return reservationService.release(reservationId);
    }
}
