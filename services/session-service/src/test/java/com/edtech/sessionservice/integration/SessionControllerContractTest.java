package com.edtech.sessionservice.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.edtech.sessionservice.domain.SessionStatus;
import com.edtech.sessionservice.domain.TeachingSession;
import com.edtech.sessionservice.domain.SeatReservation;
import com.edtech.sessionservice.repository.ReservationOutboxRepository;
import com.edtech.sessionservice.repository.SeatReservationRepository;
import com.edtech.sessionservice.repository.SessionRepository;
import com.edtech.sessionservice.repository.SessionOutboxRepository;
import com.edtech.sessionservice.repository.TeacherScheduleLockRepository;
import com.edtech.sessionservice.service.ReservationExpiryScheduler;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SessionControllerContractTest {

    private static final UUID TEACHER_ID = UUID.fromString("d24db8bf-44a8-43bf-9f78-80e17904c3b0");
    private static final UUID OTHER_TEACHER_ID = UUID.fromString("324b7f84-3421-4a86-8d3d-e1858b5a1c40");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private SessionRepository sessionRepository;

    @Autowired
    private SessionOutboxRepository outboxRepository;

    @Autowired
    private SeatReservationRepository reservationRepository;

    @Autowired
    private ReservationOutboxRepository reservationOutboxRepository;

    @Autowired
    private TeacherScheduleLockRepository scheduleLockRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ReservationExpiryScheduler expiryScheduler;

    @BeforeEach
    void cleanUp() {
        reservationOutboxRepository.deleteAll();
        reservationRepository.deleteAll();
        outboxRepository.deleteAll();
        sessionRepository.deleteAll();
        scheduleLockRepository.deleteAll();
    }

    @Test
    void shouldCreateGetUpdatePublishBrowseUnpublishAndCancelSession() throws Exception {
        String created = mockMvc.perform(post("/api/v1/sessions")
                        .header("X-Test-Teacher-Id", TEACHER_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request("Lesson", "2030-01-15T10:00:00Z", "2030-01-15T11:00:00Z", "UTC", 1, "ONE_TO_ONE")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.capacity").value(1))
                .andExpect(jsonPath("$.timeZone").value("UTC"))
                .andReturn().getResponse().getContentAsString();
        UUID id = UUID.fromString(new com.fasterxml.jackson.databind.ObjectMapper()
                .readTree(created).get("id").asText());

        mockMvc.perform(get("/api/v1/sessions/{id}", id))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/sessions/{id}", id)
                        .header("X-Test-Teacher-Id", OTHER_TEACHER_ID))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/sessions/{id}", id)
                        .header("X-Test-Teacher-Id", TEACHER_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()));

        mockMvc.perform(put("/api/v1/sessions/{id}", id)
                        .header("X-Test-Teacher-Id", OTHER_TEACHER_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request("Changed", "2030-01-15T10:00:00Z", "2030-01-15T11:00:00Z", "UTC", 1, "ONE_TO_ONE")))
                .andExpect(status().isNotFound());

        mockMvc.perform(put("/api/v1/sessions/{id}", id)
                        .header("X-Test-Teacher-Id", TEACHER_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request("Updated lesson", "2030-01-15T10:00:00Z", "2030-01-15T11:00:00Z", "UTC", 1, "ONE_TO_ONE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Updated lesson"));

        mockMvc.perform(post("/api/v1/sessions/{id}/publish", id)
                        .header("X-Test-Teacher-Id", TEACHER_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"));
        mockMvc.perform(get("/api/v1/sessions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(id.toString()));
        mockMvc.perform(get("/api/v1/sessions").param("teacherId", TEACHER_ID.toString()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/sessions").param("teacherId", TEACHER_ID.toString())
                        .header("X-Test-Teacher-Id", TEACHER_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(id.toString()));

        mockMvc.perform(post("/api/v1/sessions/{id}/unpublish", id)
                        .header("X-Test-Teacher-Id", TEACHER_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"));
        mockMvc.perform(delete("/api/v1/sessions/{id}", id)
                        .header("X-Test-Teacher-Id", TEACHER_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        mockMvc.perform(get("/api/v1/sessions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void shouldEnforceCapacityTimeAndZoneRules() throws Exception {
        mockMvc.perform(post("/api/v1/sessions")
                        .header("X-Test-Teacher-Id", TEACHER_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request("Too large one-to-one", "2030-01-15T10:00:00Z",
                                "2030-01-15T11:00:00Z", "UTC", 2, "ONE_TO_ONE")))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/sessions")
                        .header("X-Test-Teacher-Id", TEACHER_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request("Oversized group", "2030-01-15T10:00:00Z",
                                "2030-01-15T11:00:00Z", "UTC", 6, "GROUP")))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/sessions")
                        .header("X-Test-Teacher-Id", TEACHER_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request("Invalid range", "2030-01-15T11:00:00Z",
                                "2030-01-15T10:00:00Z", "UTC", 5, "GROUP")))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/sessions")
                        .header("X-Test-Teacher-Id", TEACHER_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request("Wrong offset", "2030-01-15T10:00:00-04:00",
                                "2030-01-15T11:00:00-04:00", "America/New_York", 5, "GROUP")))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/sessions")
                        .header("X-Test-Teacher-Id", TEACHER_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request("Invalid zone", "2030-01-15T10:00:00Z",
                                "2030-01-15T11:00:00Z", "Not/A_Zone", 5, "GROUP")))
                .andExpect(status().isBadRequest());

        MvcResult zonedResult = mockMvc.perform(post("/api/v1/sessions")
                        .header("X-Test-Teacher-Id", TEACHER_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request("Zoned lesson", "2030-01-15T10:00:00-05:00",
                                "2030-01-15T11:00:00-05:00", "America/New_York", 5, "GROUP")))
                .andReturn();
        assertEquals(201, zonedResult.getResponse().getStatus(), zonedResult.getResponse().getContentAsString());
        org.junit.jupiter.api.Assertions.assertEquals("America/New_York",
                new com.fasterxml.jackson.databind.ObjectMapper().readTree(zonedResult.getResponse().getContentAsString())
                        .get("timeZone").asText());
        assertEquals("2030-01-15T15:00:00Z",
                new com.fasterxml.jackson.databind.ObjectMapper().readTree(zonedResult.getResponse().getContentAsString())
                        .get("startAt").asText());
    }

    @Test
    void shouldPreventOverlappingPublishedSessionsAndAllowAdjacentOnes() throws Exception {
        UUID overlapping = create("First", "2030-01-15T10:00:00Z", "2030-01-15T11:00:00Z");
        UUID second = create("Second", "2030-01-15T10:30:00Z", "2030-01-15T12:00:00Z");

        mockMvc.perform(post("/api/v1/sessions/{id}/publish", overlapping)
                        .header("X-Test-Teacher-Id", TEACHER_ID))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/sessions/{id}/publish", second)
                        .header("X-Test-Teacher-Id", TEACHER_ID))
                .andExpect(status().isConflict());

        UUID adjacent = create("Adjacent", "2030-01-15T11:00:00Z", "2030-01-15T12:00:00Z");
        mockMvc.perform(post("/api/v1/sessions/{id}/publish", adjacent)
                        .header("X-Test-Teacher-Id", TEACHER_ID))
                .andExpect(status().isOk());
    }

    @Test
    void shouldRecordInventoryChangesForPublishedSessionLifecycle() throws Exception {
        UUID sessionId = create("Inventory event", "2030-04-15T10:00:00Z", "2030-04-15T11:00:00Z");

        mockMvc.perform(post("/api/v1/sessions/{id}/publish", sessionId)
                        .header("X-Test-Teacher-Id", TEACHER_ID))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/sessions/{id}/unpublish", sessionId)
                        .header("X-Test-Teacher-Id", TEACHER_ID))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/v1/sessions/{id}", sessionId)
                        .header("X-Test-Teacher-Id", TEACHER_ID))
                .andExpect(status().isOk());

        assertEquals(3, outboxRepository.countBySessionId(sessionId));
    }

    @Test
    void shouldReserveConfirmReleaseAndEnforceCapacityIdempotently() throws Exception {
        UUID sessionId = create("Reservable group", "2030-04-20T10:00:00Z", "2030-04-20T11:00:00Z");
        mockMvc.perform(post("/api/v1/sessions/{id}/publish", sessionId)
                        .header("X-Test-Teacher-Id", TEACHER_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availableSeats").value(5));

        UUID bookingId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        String requestId = UUID.randomUUID().toString();
        String reservation = reservationRequest(requestId, bookingId, sessionId, studentId);
        MvcResult firstHold = mockMvc.perform(post("/api/v1/internal/reservations")
                        .contentType(MediaType.APPLICATION_JSON).content(reservation))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("HELD"))
                .andReturn();
        String reservationId = new com.fasterxml.jackson.databind.ObjectMapper()
                .readTree(firstHold.getResponse().getContentAsString()).get("reservationId").asText();

        mockMvc.perform(post("/api/v1/internal/reservations")
                        .contentType(MediaType.APPLICATION_JSON).content(reservation))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reservationId").value(reservationId));
        mockMvc.perform(get("/api/v1/sessions/{id}", sessionId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availableSeats").value(4));

        mockMvc.perform(post("/api/v1/internal/reservations/{id}/confirm", reservationId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
        mockMvc.perform(post("/api/v1/internal/reservations/{id}/confirm", reservationId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));

        UUID secondBookingId = UUID.randomUUID();
        for (int i = 0; i < 4; i++) {
            mockMvc.perform(post("/api/v1/internal/reservations")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(reservationRequest(UUID.randomUUID().toString(), secondBookingId,
                                    sessionId, UUID.randomUUID())))
                    .andExpect(status().isCreated());
        }
        mockMvc.perform(post("/api/v1/internal/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reservationRequest(UUID.randomUUID().toString(), UUID.randomUUID(),
                                sessionId, UUID.randomUUID())))
                .andExpect(status().isConflict());
        mockMvc.perform(put("/api/v1/sessions/{id}", sessionId)
                        .header("X-Test-Teacher-Id", TEACHER_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request("Too small", "2030-04-20T10:00:00Z", "2030-04-20T11:00:00Z",
                                "UTC", 4, "GROUP")))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/v1/internal/reservations/{id}/release", reservationId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RELEASED"));
        mockMvc.perform(post("/api/v1/internal/reservations/{id}/release", reservationId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RELEASED"));
        mockMvc.perform(get("/api/v1/sessions/{id}", sessionId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availableSeats").value(1));
    }

    @Test
    void shouldExpireHoldsAndReleaseTheirSeats() throws Exception {
        UUID sessionId = create("Expiring group", "2030-04-25T10:00:00Z", "2030-04-25T11:00:00Z");
        mockMvc.perform(post("/api/v1/sessions/{id}/publish", sessionId)
                        .header("X-Test-Teacher-Id", TEACHER_ID))
                .andExpect(status().isOk());
        String requestId = UUID.randomUUID().toString();
        mockMvc.perform(post("/api/v1/internal/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reservationRequest(requestId, UUID.randomUUID(), sessionId, UUID.randomUUID())))
                .andExpect(status().isCreated());
        SeatReservation reservation = reservationRepository.findByReservationRequestId(requestId).orElseThrow();
        jdbcTemplate.update("update seat_reservations set expires_at = ? where id = ?",
                java.sql.Timestamp.from(java.time.Instant.now().minusSeconds(1)), reservation.getId());

        expiryScheduler.expireReservations();
        mockMvc.perform(get("/api/v1/internal/reservations/by-request/{id}", requestId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("EXPIRED"));
        mockMvc.perform(get("/api/v1/sessions/{id}", sessionId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availableSeats").value(5));
    }

    @Test
    void concurrentRequestsCannotReserveTheLastSeatTwice() throws Exception {
        UUID sessionId = create("Last seat", "2030-04-30T10:00:00Z", "2030-04-30T11:00:00Z");
        mockMvc.perform(put("/api/v1/sessions/{id}", sessionId)
                        .header("X-Test-Teacher-Id", TEACHER_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request("Last seat", "2030-04-30T10:00:00Z", "2030-04-30T11:00:00Z",
                                "UTC", 1, "ONE_TO_ONE")))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/sessions/{id}/publish", sessionId)
                        .header("X-Test-Teacher-Id", TEACHER_ID))
                .andExpect(status().isOk());

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        CompletableFuture<Integer> first = CompletableFuture.supplyAsync(
                () -> reserveAfterGate(sessionId, ready, start));
        CompletableFuture<Integer> second = CompletableFuture.supplyAsync(
                () -> reserveAfterGate(sessionId, ready, start));
        assertTrue(ready.await(5, TimeUnit.SECONDS));
        start.countDown();
        int firstStatus = first.get(10, TimeUnit.SECONDS);
        int secondStatus = second.get(10, TimeUnit.SECONDS);

        assertTrue((firstStatus == 201 && secondStatus == 409) || (firstStatus == 409 && secondStatus == 201));
        assertEquals(1, reservationRepository.count());
        mockMvc.perform(get("/api/v1/sessions/{id}", sessionId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availableSeats").value(0));
    }

    @Test
    void unpublishingReleasesHoldsAndCancellingReleasesConfirmedSeats() throws Exception {
        UUID sessionId = create("Release lifecycle", "2030-05-05T10:00:00Z", "2030-05-05T11:00:00Z");
        mockMvc.perform(post("/api/v1/sessions/{id}/publish", sessionId)
                        .header("X-Test-Teacher-Id", TEACHER_ID))
                .andExpect(status().isOk());
        String holdRequestId = UUID.randomUUID().toString();
        mockMvc.perform(post("/api/v1/internal/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reservationRequest(holdRequestId, UUID.randomUUID(), sessionId, UUID.randomUUID())))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        mockMvc.perform(post("/api/v1/sessions/{id}/unpublish", sessionId)
                        .header("X-Test-Teacher-Id", TEACHER_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availableSeats").value(5));
        mockMvc.perform(get("/api/v1/internal/reservations/by-request/{id}", holdRequestId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RELEASED"));

        mockMvc.perform(post("/api/v1/sessions/{id}/publish", sessionId)
                        .header("X-Test-Teacher-Id", TEACHER_ID))
                .andExpect(status().isOk());
        String confirmedResponse = mockMvc.perform(post("/api/v1/internal/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reservationRequest(UUID.randomUUID().toString(),
                                UUID.randomUUID(), sessionId, UUID.randomUUID())))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        UUID confirmedId = UUID.fromString(new com.fasterxml.jackson.databind.ObjectMapper()
                .readTree(confirmedResponse).get("reservationId").asText());
        mockMvc.perform(post("/api/v1/internal/reservations/{id}/confirm", confirmedId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));

        mockMvc.perform(delete("/api/v1/sessions/{id}", sessionId)
                        .header("X-Test-Teacher-Id", TEACHER_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availableSeats").value(5));
        mockMvc.perform(get("/api/v1/internal/reservations/by-request/{id}",
                        confirmedResponseRequestId(confirmedResponse)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RELEASED"));
    }

    @Test
    void concurrentOverlappingPublishRequestsMustHaveOnlyOneWinner() throws Exception {
        UUID first = create("Concurrent A", "2030-02-15T10:00:00Z", "2030-02-15T11:00:00Z");
        UUID second = create("Concurrent B", "2030-02-15T10:30:00Z", "2030-02-15T11:30:00Z");
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        CompletableFuture<Integer> firstResult = CompletableFuture.supplyAsync(
                () -> publishAfterGate(first, ready, start));
        CompletableFuture<Integer> secondResult = CompletableFuture.supplyAsync(
                () -> publishAfterGate(second, ready, start));
        assertTrue(ready.await(5, TimeUnit.SECONDS));
        start.countDown();

        int firstStatus = firstResult.get(10, TimeUnit.SECONDS);
        int secondStatus = secondResult.get(10, TimeUnit.SECONDS);
        assertNotEquals(firstStatus, secondStatus);
        assertTrue((firstStatus == 200 && secondStatus == 409) || (firstStatus == 409 && secondStatus == 200));
        assertEquals(1, sessionRepository.findByTeacherIdOrderByStartAtAsc(TEACHER_ID).stream()
                .filter(session -> session.getStartAt().isBefore(java.time.Instant.parse("2030-02-15T11:00:00Z"))
                        && session.getEndAt().isAfter(java.time.Instant.parse("2030-02-15T10:30:00Z"))
                        && session.getStatus() == SessionStatus.PUBLISHED)
                .count());
    }

    @Test
    void concurrentFirstCreatesMustPersistBothDefinitionsAndUseOneTeacherLock() throws Exception {
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        CompletableFuture<MvcResult> first = CompletableFuture.supplyAsync(
                () -> createAfterGate(ready, start, "First create", "2030-03-15T10:00:00Z"));
        CompletableFuture<MvcResult> second = CompletableFuture.supplyAsync(
                () -> createAfterGate(ready, start, "Second create", "2030-03-15T12:00:00Z"));
        assertTrue(ready.await(5, TimeUnit.SECONDS));
        start.countDown();
        assertEquals(201, first.get(10, TimeUnit.SECONDS).getResponse().getStatus());
        assertEquals(201, second.get(10, TimeUnit.SECONDS).getResponse().getStatus());
        assertEquals(2, sessionRepository.findByTeacherIdOrderByStartAtAsc(OTHER_TEACHER_ID).size());
        assertTrue(scheduleLockRepository.findById(OTHER_TEACHER_ID).isPresent());
    }

    private UUID create(String title, String startAt, String endAt) throws Exception {
        String response = mockMvc.perform(post("/api/v1/sessions")
                        .header("X-Test-Teacher-Id", TEACHER_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request(title, startAt, endAt, "UTC", 5, "GROUP")))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(new com.fasterxml.jackson.databind.ObjectMapper().readTree(response).get("id").asText());
    }

    private int publishAfterGate(UUID id, CountDownLatch ready, CountDownLatch start) {
        ready.countDown();
        try {
            if (!start.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Concurrency test gate timed out");
            }
            return mockMvc.perform(post("/api/v1/sessions/{id}/publish", id)
                            .header("X-Test-Teacher-Id", TEACHER_ID))
                    .andReturn().getResponse().getStatus();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private int reserveAfterGate(UUID sessionId, CountDownLatch ready, CountDownLatch start) {
        ready.countDown();
        try {
            if (!start.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Reservation concurrency test gate timed out");
            }
            return mockMvc.perform(post("/api/v1/internal/reservations")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(reservationRequest(UUID.randomUUID().toString(),
                                    UUID.randomUUID(), sessionId, UUID.randomUUID())))
                    .andReturn().getResponse().getStatus();
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    private MvcResult createAfterGate(CountDownLatch ready, CountDownLatch start, String title, String startAt) {
        ready.countDown();
        try {
            if (!start.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Concurrency test gate timed out");
            }
            String endAt = java.time.Instant.parse(startAt).plusSeconds(3600).toString();
            return mockMvc.perform(post("/api/v1/sessions")
                            .header("X-Test-Teacher-Id", OTHER_TEACHER_ID)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(request(title, startAt, endAt, "UTC", 1, "ONE_TO_ONE")))
                    .andReturn();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private String request(String title, String startAt, String endAt, String timeZone,
                           int capacity, String sessionType) {
        return """
                {
                  "title": "%s",
                  "description": "Test session",
                  "sessionType": "%s",
                  "capacity": %d,
                  "startAt": "%s",
                  "endAt": "%s",
                  "timeZone": "%s"
                }
                """.formatted(title, sessionType, capacity, startAt, endAt, timeZone);
    }

    private String reservationRequest(String requestId, UUID bookingId, UUID sessionId, UUID studentId) {
        return """
                {
                  "reservationRequestId": "%s",
                  "bookingId": "%s",
                  "sessionId": "%s",
                  "studentId": "%s"
                }
                """.formatted(requestId, bookingId, sessionId, studentId);
    }

    private String confirmedResponseRequestId(String response) throws Exception {
        return new com.fasterxml.jackson.databind.ObjectMapper().readTree(response)
                .get("reservationRequestId").asText();
    }
}
