package com.edtech.bookingservice.controller;

import com.edtech.bookingservice.domain.BookingResult;
import com.edtech.bookingservice.dto.BookingResponse;
import com.edtech.bookingservice.dto.CreateBookingRequest;
import com.edtech.bookingservice.dto.SessionCatalogResponse;
import com.edtech.bookingservice.service.BookingCancellationService;
import com.edtech.bookingservice.service.BookingCommandService;
import com.edtech.bookingservice.service.BookingQueryService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping({"/api/v1", "/api"})
public class BookingController {

    private final BookingCommandService commandService;
    private final BookingCancellationService cancellationService;
    private final BookingQueryService queryService;

    public BookingController(BookingCommandService commandService,
                             BookingCancellationService cancellationService,
                             BookingQueryService queryService) {
        this.commandService = commandService;
        this.cancellationService = cancellationService;
        this.queryService = queryService;
    }

    @GetMapping("/sessions")
    public List<SessionCatalogResponse> listSessions() {
        return queryService.listSessions();
    }

    @GetMapping("/sessions/{sessionId}")
    public SessionCatalogResponse getSession(@PathVariable UUID sessionId) {
        return queryService.getSession(sessionId);
    }

    @PostMapping(value = "/bookings", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<String> createBooking(
            @RequestHeader("X-Test-Student-Id") UUID testStudentId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody CreateBookingRequest request) {
        BookingResult result = commandService.create(testStudentId, idempotencyKey, request);
        return ResponseEntity.status(HttpStatusCode.valueOf(result.status()))
                .contentType(MediaType.APPLICATION_JSON).body(result.body());
    }

    @GetMapping("/bookings/{bookingId}")
    public BookingResponse getBooking(@RequestHeader("X-Test-Student-Id") UUID testStudentId,
                                      @PathVariable UUID bookingId) {
        return queryService.getBooking(testStudentId, bookingId);
    }

    @GetMapping("/me/bookings")
    public List<BookingResponse> getMyBookings(@RequestHeader("X-Test-Student-Id") UUID testStudentId) {
        return queryService.getBookings(testStudentId);
    }

    @PostMapping("/bookings/{bookingId}/cancel")
    public BookingResponse cancelBooking(@RequestHeader("X-Test-Student-Id") UUID testStudentId,
                                         @PathVariable UUID bookingId) {
        return cancellationService.cancel(testStudentId, bookingId);
    }
}