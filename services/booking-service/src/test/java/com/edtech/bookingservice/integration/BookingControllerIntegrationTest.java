package com.edtech.bookingservice.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.edtech.bookingservice.domain.BookingStatus;
import com.edtech.bookingservice.domain.BookableSession;
import com.edtech.bookingservice.domain.InventoryStatus;
import com.edtech.bookingservice.messaging.SessionInventoryEvent;
import com.edtech.bookingservice.repository.BookableSessionRepository;
import com.edtech.bookingservice.repository.BookingRepository;
import com.edtech.bookingservice.repository.IdempotencyRepository;
import com.edtech.bookingservice.service.InventoryProjectionService;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BookingControllerIntegrationTest {

    private static final UUID TEACHER_ID = UUID.fromString("f1f74db4-e6fd-49ef-a015-86113c8e8f91");
    private static final UUID STUDENT_ID = UUID.fromString("239d5f87-38de-4ac7-a617-66214f95f7ce");
    private static final UUID OTHER_STUDENT_ID = UUID.fromString("b14d6a77-7ce8-44b9-80e9-e8a9e3cae31c");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private BookableSessionRepository sessionRepository;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private IdempotencyRepository idempotencyRepository;

    @Autowired
    private InventoryProjectionService projectionService;

    @BeforeEach
    void cleanUp() {
        idempotencyRepository.deleteAll();
        bookingRepository.deleteAll();
        sessionRepository.deleteAll();
    }

    @Test
    void shouldReplayIdenticalIdempotentRequestAndRejectChangedPayload() throws Exception {
        UUID sessionId = publishInventory(1);
        MvcResult first = createBooking(STUDENT_ID, sessionId, "retry-key");
        MvcResult replay = createBooking(STUDENT_ID, sessionId, "retry-key");

        assertEquals(201, first.getResponse().getStatus());
        assertEquals(first.getResponse().getContentAsString(), replay.getResponse().getContentAsString());
        assertEquals(1, bookingRepository.count());
        assertEquals(1, sessionRepository.findById(sessionId).orElseThrow().getBookedCount());

        UUID anotherSession = publishInventory(1);
        mockMvc.perform(post("/api/v1/bookings")
                        .header("X-Test-Student-Id", STUDENT_ID)
                        .header("Idempotency-Key", "retry-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request(anotherSession)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));
        assertEquals(1, bookingRepository.count());
    }

    @Test
    void shouldPreventDuplicateBookingAndKeepBookingsPrivateToStudent() throws Exception {
        UUID sessionId = publishInventory(2);
        MvcResult created = createBooking(STUDENT_ID, sessionId, "first-key");
        UUID bookingId = UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .get("id").asText());

        createBooking(STUDENT_ID, sessionId, "different-key");
        mockMvc.perform(get("/api/v1/bookings/{bookingId}", bookingId)
                        .header("X-Test-Student-Id", STUDENT_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
        mockMvc.perform(get("/api/v1/bookings/{bookingId}", bookingId)
                        .header("X-Test-Student-Id", OTHER_STUDENT_ID))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/me/bookings").header("X-Test-Student-Id", STUDENT_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        assertEquals(1, bookingRepository.count());
        assertEquals(1, sessionRepository.findById(sessionId).orElseThrow().getBookedCount());
    }

    @Test
    void shouldRejectFullSessionAndMakeCancellationRetrySafe() throws Exception {
        UUID sessionId = publishInventory(1);
        MvcResult created = createBooking(STUDENT_ID, sessionId, "student-one");
        UUID bookingId = UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .get("id").asText());

        mockMvc.perform(post("/api/v1/bookings")
                        .header("X-Test-Student-Id", OTHER_STUDENT_ID)
                        .header("Idempotency-Key", "student-two")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request(sessionId)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SESSION_FULL"));

        mockMvc.perform(post("/api/v1/bookings/{bookingId}/cancel", bookingId)
                        .header("X-Test-Student-Id", STUDENT_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        mockMvc.perform(post("/api/v1/bookings/{bookingId}/cancel", bookingId)
                        .header("X-Test-Student-Id", STUDENT_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        assertEquals(BookingStatus.CANCELLED, bookingRepository.findById(bookingId).orElseThrow().getStatus());
        assertEquals(0, sessionRepository.findById(sessionId).orElseThrow().getBookedCount());
    }

    @Test
    void shouldIgnoreDuplicateAndOutOfOrderInventoryEvents() {
        UUID sessionId = UUID.randomUUID();
        SessionInventoryEvent published = inventoryEvent(sessionId, 2, 4,
                SessionInventoryEvent.SourceSessionStatus.PUBLISHED);
        projectionService.apply(published);
        projectionService.apply(published);
        projectionService.apply(inventoryEvent(sessionId, 1, 1,
                SessionInventoryEvent.SourceSessionStatus.CANCELLED));

        BookableSession session = sessionRepository.findById(sessionId).orElseThrow();
        assertEquals(2, session.getSourceVersion());
        assertEquals(4, session.getMaxCapacity());
        assertEquals(InventoryStatus.PUBLISHED, session.getStatus());
    }

    private UUID publishInventory(int capacity) {
        UUID sessionId = UUID.randomUUID();
        projectionService.apply(inventoryEvent(sessionId, 1, capacity,
                SessionInventoryEvent.SourceSessionStatus.PUBLISHED));
        return sessionId;
    }

    private SessionInventoryEvent inventoryEvent(UUID sessionId, long version, int capacity,
                                                   SessionInventoryEvent.SourceSessionStatus status) {
        Instant startAt = Instant.now().plusSeconds(86_400);
        return new SessionInventoryEvent(UUID.randomUUID(), 1, sessionId, version, TEACHER_ID,
                "Algebra tutoring", "Practice and review", capacity == 1
                        ? com.edtech.bookingservice.domain.SessionType.ONE_TO_ONE
                        : com.edtech.bookingservice.domain.SessionType.GROUP,
                capacity, startAt, startAt.plusSeconds(3600), "UTC", status, Instant.now());
    }

    private MvcResult createBooking(UUID studentId, UUID sessionId, String idempotencyKey) throws Exception {
        return mockMvc.perform(post("/api/v1/bookings")
                        .header("X-Test-Student-Id", studentId)
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request(sessionId)))
                .andReturn();
    }

    private String request(UUID sessionId) {
        return "{\"sessionId\":\"%s\"}".formatted(sessionId);
    }
}