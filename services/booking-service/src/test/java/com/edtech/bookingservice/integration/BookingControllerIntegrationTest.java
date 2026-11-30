package com.edtech.bookingservice.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.edtech.bookingservice.domain.BookingStatus;
import com.edtech.bookingservice.dto.ReservationRequest;
import com.edtech.bookingservice.dto.ReservationResponse;
import com.edtech.bookingservice.dto.SessionCatalogResponse;
import com.edtech.bookingservice.dto.UserProfileResponse;
import com.edtech.bookingservice.repository.BookingOutboxRepository;
import com.edtech.bookingservice.repository.BookingRepository;
import com.edtech.bookingservice.repository.IdempotencyRepository;
import com.edtech.bookingservice.service.SessionServiceClient;
import com.edtech.bookingservice.service.UserServiceClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BookingControllerIntegrationTest {

    private static final UUID TEACHER_ID = UUID.fromString("f1f74db4-e6fd-49ef-a015-86113c8e8f91");
    private static final UUID STUDENT_ID = UUID.fromString("239d5f87-38de-4ac7-a617-66214f95f7ce");
    private static final UUID OTHER_STUDENT_ID = UUID.fromString("b14d6a77-7ce8-44b9-80e9-e8a9e3cae31c");
    private static final UUID RESERVATION_ID = UUID.fromString("d6ed3df7-8cb6-48f8-8141-3cc3b8f1ef3a");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private IdempotencyRepository idempotencyRepository;

    @Autowired
    private BookingOutboxRepository outboxRepository;

    @MockBean
    private SessionServiceClient sessionServiceClient;

    @MockBean
    private UserServiceClient userServiceClient;

    @BeforeEach
    void cleanUp() {
        idempotencyRepository.deleteAll();
        outboxRepository.deleteAll();
        bookingRepository.deleteAll();
        when(userServiceClient.getUser(STUDENT_ID))
                .thenReturn(new UserProfileResponse(STUDENT_ID, "STUDENT", "ACTIVE"));
        when(userServiceClient.getUser(OTHER_STUDENT_ID))
                .thenReturn(new UserProfileResponse(OTHER_STUDENT_ID, "STUDENT", "ACTIVE"));
        when(sessionServiceClient.getSession(any(UUID.class)))
                .thenAnswer(invocation -> publishedSession(invocation.getArgument(0)));
    }

    @Test
    void shouldReserveConfirmAndReplayAnIdempotentBooking() throws Exception {
        UUID sessionId = UUID.randomUUID();
        mockPublishedSession(sessionId);
        when(sessionServiceClient.reserve(any(ReservationRequest.class)))
                .thenAnswer(invocation -> reservation(
                        ((ReservationRequest) invocation.getArgument(0)).bookingId(), "HELD"));
        when(sessionServiceClient.confirm(RESERVATION_ID))
                .thenReturn(reservation(null, "CONFIRMED"));

        String first = createBooking(STUDENT_ID, sessionId, "retry-key")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.teacherId").value(TEACHER_ID.toString()))
                .andReturn().getResponse().getContentAsString();
        String replay = createBooking(STUDENT_ID, sessionId, "retry-key")
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        assertEquals(first, replay);
        assertEquals(1, bookingRepository.count());
        assertEquals(1, outboxRepository.count());
        assertEquals(BookingStatus.CONFIRMED, bookingRepository.findAll().get(0).getStatus());
    }

    @Test
    void shouldEnforceStudentActiveBookingLimitAndPreventDuplicateSessions() throws Exception {
        UUID firstSession = UUID.randomUUID();
        mockPublishedSession(firstSession);
        when(sessionServiceClient.reserve(any(ReservationRequest.class)))
                .thenAnswer(invocation -> reservation(
                        ((ReservationRequest) invocation.getArgument(0)).bookingId(), "HELD"));
        when(sessionServiceClient.confirm(RESERVATION_ID)).thenReturn(reservation(null, "CONFIRMED"));
        createBooking(STUDENT_ID, firstSession, "booking-one").andExpect(status().isCreated());

        createBooking(STUDENT_ID, firstSession, "booking-duplicate")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ALREADY_BOOKED"));
        createBooking(STUDENT_ID, UUID.randomUUID(), "booking-two").andExpect(status().isCreated());
        createBooking(STUDENT_ID, UUID.randomUUID(), "booking-three").andExpect(status().isCreated());
        createBooking(STUDENT_ID, UUID.randomUUID(), "booking-four")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ACTIVE_BOOKING_LIMIT_REACHED"));
    }

    @Test
    void shouldKeepBookingPendingAndRecoverAfterSessionServiceFailure() throws Exception {
        UUID sessionId = UUID.randomUUID();
        mockPublishedSession(sessionId);
        when(sessionServiceClient.reserve(any(ReservationRequest.class)))
                .thenAnswer(invocation -> reservation(
                        ((ReservationRequest) invocation.getArgument(0)).bookingId(), "HELD"));
        when(sessionServiceClient.confirm(RESERVATION_ID))
                .thenThrow(new HttpServerErrorException(HttpStatus.SERVICE_UNAVAILABLE))
                .thenReturn(reservation(null, "CONFIRMED"));

        String firstBody = createBooking(STUDENT_ID, sessionId, "recover-key")
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn().getResponse().getContentAsString();
        UUID bookingId = UUID.fromString(objectMapper.readTree(firstBody).get("id").asText());
        assertEquals(BookingStatus.PENDING, bookingRepository.findById(bookingId).orElseThrow().getStatus());

        createBooking(STUDENT_ID, sessionId, "recover-key")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
        assertEquals(BookingStatus.CONFIRMED, bookingRepository.findById(bookingId).orElseThrow().getStatus());
        assertEquals(1, bookingRepository.count());
    }

    @Test
    void shouldPersistSessionFullFailureWithoutCreatingConfirmedBooking() throws Exception {
        UUID sessionId = UUID.randomUUID();
        mockPublishedSession(sessionId);
        when(sessionServiceClient.reserve(any(ReservationRequest.class)))
                .thenThrow(new HttpClientErrorException(HttpStatus.CONFLICT));

        createBooking(STUDENT_ID, sessionId, "full-session")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RESERVATION_UNAVAILABLE"));
        assertEquals(0, bookingRepository.countByStudentIdAndStatusIn(
                STUDENT_ID, java.util.List.of(BookingStatus.CONFIRMED)));
    }

    @Test
    void shouldProxyPublishedSessionListToSessionService() throws Exception {
        when(sessionServiceClient.listSessions()).thenReturn(java.util.List.of());
        mockMvc.perform(get("/api/v1/sessions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void cancellationReleasesTheSessionReservationAndIsRetrySafe() throws Exception {
        UUID sessionId = UUID.randomUUID();
        mockPublishedSession(sessionId);
        when(sessionServiceClient.reserve(any(ReservationRequest.class)))
                .thenAnswer(invocation -> reservation(
                        ((ReservationRequest) invocation.getArgument(0)).bookingId(), "HELD"));
        when(sessionServiceClient.confirm(RESERVATION_ID)).thenReturn(reservation(null, "CONFIRMED"));
        when(sessionServiceClient.release(RESERVATION_ID)).thenReturn(reservation(null, "RELEASED"));
        String response = createBooking(STUDENT_ID, sessionId, "cancel-key")
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        UUID bookingId = UUID.fromString(objectMapper.readTree(response).get("id").asText());

        for (int attempt = 0; attempt < 2; attempt++) {
            mockMvc.perform(post("/api/v1/bookings/{id}/cancel", bookingId)
                            .header("X-Test-Student-Id", STUDENT_ID))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("CANCELLED"));
        }

        assertEquals(BookingStatus.CANCELLED, bookingRepository.findById(bookingId).orElseThrow().getStatus());
        assertEquals(2, outboxRepository.count());
        verify(sessionServiceClient).release(RESERVATION_ID);
    }

    private org.springframework.test.web.servlet.ResultActions createBooking(
            UUID studentId, UUID sessionId, String idempotencyKey) throws Exception {
        return mockMvc.perform(post("/api/v1/bookings")
                .header("X-Test-Student-Id", studentId)
                .header("Idempotency-Key", idempotencyKey)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"sessionId\":\"%s\"}".formatted(sessionId)));
    }

    private void mockPublishedSession(UUID sessionId) {
        when(sessionServiceClient.getSession(sessionId)).thenReturn(publishedSession(sessionId));
    }

    private SessionCatalogResponse publishedSession(UUID sessionId) {
        Instant startAt = Instant.now().plusSeconds(86_400);
        return new SessionCatalogResponse(
                sessionId, TEACHER_ID, "Algebra tutoring", "Practice and review", "GROUP",
                5, 5, startAt, startAt.plusSeconds(3600), "UTC", "PUBLISHED", Instant.now(), Instant.now());
    }

    private ReservationResponse reservation(UUID bookingId, String status) {
        return new ReservationResponse(RESERVATION_ID, "request-id", bookingId, UUID.randomUUID(),
                STUDENT_ID, status, Instant.now().plusSeconds(300));
    }

}
