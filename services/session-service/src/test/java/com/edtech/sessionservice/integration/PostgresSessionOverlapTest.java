package com.edtech.sessionservice.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.edtech.sessionservice.domain.SessionStatus;
import com.edtech.sessionservice.repository.SessionOutboxRepository;
import com.edtech.sessionservice.repository.SessionRepository;
import com.edtech.sessionservice.repository.TeacherScheduleLockRepository;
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
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class PostgresSessionOverlapTest {

    private static final UUID TEACHER_ID = UUID.fromString("c1b6c778-4d07-4691-a7a8-2c2d301499fa");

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
    private SessionRepository sessionRepository;

    @Autowired
    private SessionOutboxRepository outboxRepository;

    @Autowired
    private TeacherScheduleLockRepository scheduleLockRepository;

    @BeforeEach
    void cleanUp() {
        outboxRepository.deleteAll();
        sessionRepository.deleteAll();
        scheduleLockRepository.deleteAll();
    }

    @Test
    void concurrentOverlappingPublicationsHaveOneWinnerInPostgres() throws Exception {
        UUID firstId = create("2032-05-10T10:00:00Z", "2032-05-10T11:00:00Z");
        UUID secondId = create("2032-05-10T10:30:00Z", "2032-05-10T11:30:00Z");
        List<MvcResult> results = race(firstId, secondId);

        assertEquals(1, results.stream().filter(result -> result.getResponse().getStatus() == 200).count());
        assertEquals(1, results.stream().filter(result -> result.getResponse().getStatus() == 409).count());
        assertEquals(1, sessionRepository.findByTeacherIdOrderByStartAtAsc(TEACHER_ID).stream()
                .filter(session -> session.getStatus() == SessionStatus.PUBLISHED).count());
    }

    private UUID create(String startAt, String endAt) throws Exception {
        String request = """
                {"title":"Postgres overlap test","sessionType":"ONE_TO_ONE","capacity":1,
                 "startAt":"%s","endAt":"%s","timeZone":"UTC"}
                """.formatted(startAt, endAt);
        String response = mockMvc.perform(post("/api/v1/sessions")
                        .header("X-Test-Teacher-Id", TEACHER_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(new com.fasterxml.jackson.databind.ObjectMapper().readTree(response).get("id").asText());
    }

    private List<MvcResult> race(UUID firstId, UUID secondId) throws Exception {
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        CompletableFuture<MvcResult> first = CompletableFuture.supplyAsync(
                () -> publish(firstId, ready, start));
        CompletableFuture<MvcResult> second = CompletableFuture.supplyAsync(
                () -> publish(secondId, ready, start));
        assertTrue(ready.await(5, TimeUnit.SECONDS));
        start.countDown();
        return List.of(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS));
    }

    private MvcResult publish(UUID sessionId, CountDownLatch ready, CountDownLatch start) {
        ready.countDown();
        try {
            if (!start.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Concurrency test gate timed out");
            }
            return mockMvc.perform(post("/api/v1/sessions/{id}/publish", sessionId)
                            .header("X-Test-Teacher-Id", TEACHER_ID))
                    .andReturn();
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }
}