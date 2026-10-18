package com.edtech.sessionservice.controller;

import com.edtech.sessionservice.dto.SessionRequest;
import com.edtech.sessionservice.dto.SessionResponse;
import com.edtech.sessionservice.service.SessionService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/sessions")
public class SessionController {

    private final SessionService sessionService;

    public SessionController(SessionService sessionService) {
        this.sessionService = sessionService;
    }

    @PostMapping
    public ResponseEntity<SessionResponse> create(
            @RequestHeader("X-Test-Teacher-Id") UUID testTeacherId,
            @Valid @RequestBody SessionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(sessionService.create(testTeacherId, request));
    }

    @GetMapping("/{id}")
    public SessionResponse get(@PathVariable UUID id,
                               @RequestHeader(value = "X-Test-Teacher-Id", required = false) UUID testTeacherId) {
        return sessionService.get(id, testTeacherId);
    }

    @GetMapping
    public List<SessionResponse> list(
            @RequestParam(required = false) UUID teacherId,
            @RequestHeader(value = "X-Test-Teacher-Id", required = false) UUID testTeacherId) {
        return sessionService.list(teacherId, testTeacherId);
    }

    @PutMapping("/{id}")
    public SessionResponse update(@PathVariable UUID id,
                                  @RequestHeader("X-Test-Teacher-Id") UUID testTeacherId,
                                  @Valid @RequestBody SessionRequest request) {
        return sessionService.update(id, testTeacherId, request);
    }

    @PostMapping("/{id}/publish")
    public SessionResponse publish(@PathVariable UUID id,
                                   @RequestHeader("X-Test-Teacher-Id") UUID testTeacherId) {
        return sessionService.publish(id, testTeacherId);
    }

    @PostMapping("/{id}/unpublish")
    public SessionResponse unpublish(@PathVariable UUID id,
                                     @RequestHeader("X-Test-Teacher-Id") UUID testTeacherId) {
        return sessionService.unpublish(id, testTeacherId);
    }

    @DeleteMapping("/{id}")
    public SessionResponse cancel(@PathVariable UUID id,
                                  @RequestHeader("X-Test-Teacher-Id") UUID testTeacherId) {
        return sessionService.cancel(id, testTeacherId);
    }
}
