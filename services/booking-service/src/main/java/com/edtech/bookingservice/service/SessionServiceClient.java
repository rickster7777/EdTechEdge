package com.edtech.bookingservice.service;

import com.edtech.bookingservice.dto.ReservationRequest;
import com.edtech.bookingservice.dto.ReservationResponse;
import com.edtech.bookingservice.dto.SessionCatalogResponse;
import java.util.List;
import java.util.UUID;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.http.client.SimpleClientHttpRequestFactory;

@Component
public class SessionServiceClient {

    private final RestClient restClient;

    public SessionServiceClient(RestClient.Builder builder,
                                @Value("${app.services.session.base-url}") String baseUrl) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(2));
        requestFactory.setReadTimeout(Duration.ofSeconds(5));
        this.restClient = builder.baseUrl(baseUrl).requestFactory(requestFactory).build();
    }

    public List<SessionCatalogResponse> listSessions() {
        return restClient.get().uri("/api/v1/sessions")
                .retrieve().body(new ParameterizedTypeReference<>() {});
    }

    public SessionCatalogResponse getSession(UUID sessionId) {
        return restClient.get().uri("/api/v1/sessions/{id}", sessionId)
                .retrieve().body(SessionCatalogResponse.class);
    }

    public ReservationResponse reserve(ReservationRequest request) {
        return restClient.post().uri("/internal/reservations")
                .body(request).retrieve().body(ReservationResponse.class);
    }

    public ReservationResponse findReservation(String requestId) {
        return restClient.get().uri("/internal/reservations/by-request/{requestId}", requestId)
                .retrieve().body(ReservationResponse.class);
    }

    public ReservationResponse confirm(UUID reservationId) {
        return restClient.post().uri("/internal/reservations/{id}/confirm", reservationId)
                .retrieve().body(ReservationResponse.class);
    }

    public ReservationResponse release(UUID reservationId) {
        return restClient.post().uri("/internal/reservations/{id}/release", reservationId)
                .retrieve().body(ReservationResponse.class);
    }
}
