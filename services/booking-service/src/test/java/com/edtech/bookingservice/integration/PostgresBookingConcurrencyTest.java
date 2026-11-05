package com.edtech.bookingservice.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.edtech.bookingservice.domain.Booking;
import com.edtech.bookingservice.domain.BookableSession;
import com.edtech.bookingservice.domain.SessionType;
import com.edtech.bookingservice.messaging.SessionInventoryEvent;
import com.edtech.bookingservice.repository.BookableSessionRepository;
import com.edtech.bookingservice.repository.BookingRepository;
import com.edtech.bookingservice.repository.IdempotencyRepository;
import com.edtech.bookingservice.service.InventoryProjectionService;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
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
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.containers.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class PostgresBookingConcurrencyTest {

    private static final UUID TEACHER_ID = UUID.fromString("f1f74db4-e6fd-49ef-a015-86113c8e8f91");
    private static final UUID BASE_STUDENT_ID = UUID.fromString("239d5f87-38de-4ac7-a617-66214f95f7ce");

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    private MockMvc mockMvc;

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
    void onlyOneStudentCanClaimTheLastSeatConcurrently() throws Exception {
        UUID sessionId = createSession(5);
        for (int index = 0; index < 4; index++) {
            postBooking(student(index), sessionId, "seed-" + index);
        }

        List<MvcResult> results = race(
                () -> postBooking(student(10), sessionId, "last-seat-a"),
                () -> postBooking(student(11), sessionId, "last-seat-b"));

        assertEquals(1, results.stream().filter(result -> result.getResponse().getStatus() == 201).count());
        assertEquals(1, results.stream().filter(result -> result.getResponse().getStatus() == 409).count());
        assertEquals(5, bookingRepository.count());
        assertEquals(5, sessionRepository.findById(sessionId).orElseThrow().getBookedCount());
    }

    @Test
    void parallelRetriesWithSameIdempotencyKeyCreateOneLogicalBooking() throws Exception {
        UUID sessionId = createSession(5);
        List<MvcResult> results = race(
                () -> postBooking(BASE_STUDENT_ID, sessionId, "same-key"),
                () -> postBooking(BASE_STUDENT_ID, sessionId, "same-key"));

        assertEquals(201, results.get(0).getResponse().getStatus());
        assertEquals(201, results.get(1).getResponse().getStatus());
        assertEquals(results.get(0).getResponse().getContentAsString(),
                results.get(1).getResponse().getContentAsString());
        assertEquals(1, bookingRepository.count());
        assertEquals(1, sessionRepository.findById(sessionId).orElseThrow().getBookedCount());
    }

    @Test
    void parallelDifferentKeysForOneStudentCannotCreateMultipleBookings() throws Exception {
        UUID sessionId = createSession(5);
        List<MvcResult> results = race(
                () -> postBooking(BASE_STUDENT_ID, sessionId, "student-key-a"),
                () -> postBooking(BASE_STUDENT_ID, sessionId, "student-key-b"));

        assertEquals(1, results.stream().filter(result -> result.getResponse().getStatus() == 201).count());
        assertEquals(1, results.stream().filter(result -> result.getResponse().getStatus() == 409).count());
        assertEquals(1, bookingRepository.count());
        assertEquals(1, sessionRepository.findById(sessionId).orElseThrow().getBookedCount());
    }

    private UUID createSession(int capacity) {
        UUID sessionId = UUID.randomUUID();
        Instant startAt = Instant.now().plusSeconds(86_400);
        projectionService.apply(new SessionInventoryEvent(UUID.randomUUID(), 1, sessionId, 1, TEACHER_ID,
                "Concurrency test", null, SessionType.GROUP, capacity, startAt,
                startAt.plusSeconds(3600), "UTC", SessionInventoryEvent.SourceSessionStatus.PUBLISHED,
                Instant.now()));
        return sessionId;
    }

    private UUID student(int index) {
        return new UUID(BASE_STUDENT_ID.getMostSignificantBits(), BASE_STUDENT_ID.getLeastSignificantBits() + index);
    }

    private MvcResult postBooking(UUID studentId, UUID sessionId, String key) {
        try {
            return mockMvc.perform(post("/api/v1/bookings")
                            .header("X-Test-Student-Id", studentId)
                            .header("Idempotency-Key", key)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"sessionId\":\"%s\"}".formatted(sessionId)))
                    .andReturn();
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    @SafeVarargs
    private final List<MvcResult> race(java.util.function.Supplier<MvcResult>... requests) throws Exception {
        CountDownLatch ready = new CountDownLatch(requests.length);
        CountDownLatch start = new CountDownLatch(1);
        List<CompletableFuture<MvcResult>> futures = new ArrayList<>();
        for (var request : requests) {
            futures.add(CompletableFuture.supplyAsync(() -> {
                ready.countDown();
                try {
                    if (!start.await(5, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("Concurrency test gate timed out");
                    }
                    return request.get();
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(exception);
                }
            }));
        }
        assertTrue(ready.await(5, TimeUnit.SECONDS));
        start.countDown();
        List<MvcResult> results = new ArrayList<>();
        for (var future : futures) {
            results.add(future.get(15, TimeUnit.SECONDS));
        }
        return results;
    }
}