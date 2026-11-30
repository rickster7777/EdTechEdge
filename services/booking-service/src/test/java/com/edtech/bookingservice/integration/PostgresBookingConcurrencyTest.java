package com.edtech.bookingservice.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.edtech.bookingservice.domain.Booking;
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
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class PostgresBookingConcurrencyTest {

    private static final UUID STUDENT_ID = UUID.fromString("239d5f87-38de-4ac7-a617-66214f95f7ce");
    private static final UUID RESERVATION_ID = UUID.fromString("d6ed3df7-8cb6-48f8-8141-3cc3b8f1ef3a");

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
        when(userServiceClient.getUser(any(UUID.class)))
                .thenAnswer(invocation -> new UserProfileResponse(invocation.getArgument(0), "STUDENT", "ACTIVE"));
        when(sessionServiceClient.getSession(any(UUID.class)))
                .thenAnswer(invocation -> publishedSession(invocation.getArgument(0)));
        when(sessionServiceClient.reserve(any(ReservationRequest.class)))
                .thenAnswer(invocation -> {
                    ReservationRequest request = invocation.getArgument(0);
                    return new ReservationResponse(RESERVATION_ID, request.reservationRequestId(),
                            request.bookingId(), request.sessionId(), request.studentId(),
                            "HELD", Instant.now().plusSeconds(300));
                });
        when(sessionServiceClient.confirm(any(UUID.class)))
                .thenAnswer(invocation -> new ReservationResponse(RESERVATION_ID, "request-id",
                        null, null, null, "CONFIRMED", Instant.now().plusSeconds(300)));
    }

    @Test
    void concurrentRequestsCannotExceedStudentBookingLimit() throws Exception {
        postBooking(STUDENT_ID, UUID.randomUUID(), "seed-one");
        postBooking(STUDENT_ID, UUID.randomUUID(), "seed-two");
        List<MvcResult> results = race(
                () -> postBooking(STUDENT_ID, UUID.randomUUID(), "race-a"),
                () -> postBooking(STUDENT_ID, UUID.randomUUID(), "race-b"));

        assertEquals(1, results.stream().filter(result -> result.getResponse().getStatus() == 201).count());
        assertEquals(1, results.stream().filter(result -> result.getResponse().getStatus() == 409).count());
        assertEquals(3, bookingRepository.count());
        assertEquals(3, bookingRepository.countByStudentIdAndStatusIn(
                STUDENT_ID, List.of(BookingStatus.PENDING, BookingStatus.CONFIRMED)));
    }

    @Test
    void parallelRetriesWithSameIdempotencyKeyCreateOneLogicalBooking() throws Exception {
        UUID sessionId = UUID.randomUUID();
        List<MvcResult> results = race(
                () -> postBooking(STUDENT_ID, sessionId, "same-key"),
                () -> postBooking(STUDENT_ID, sessionId, "same-key"));

        assertEquals(201, results.get(0).getResponse().getStatus());
        assertEquals(201, results.get(1).getResponse().getStatus());
        assertEquals(results.get(0).getResponse().getContentAsString(),
                results.get(1).getResponse().getContentAsString());
        assertEquals(1, bookingRepository.count());
    }

    private SessionCatalogResponse publishedSession(UUID sessionId) {
        Instant startAt = Instant.now().plusSeconds(86_400);
        return new SessionCatalogResponse(sessionId, UUID.randomUUID(), "Concurrency test", null,
                "GROUP", 5, 5, startAt, startAt.plusSeconds(3600), "UTC", "PUBLISHED",
                Instant.now(), Instant.now());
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
