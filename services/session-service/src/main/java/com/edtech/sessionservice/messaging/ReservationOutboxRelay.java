package com.edtech.sessionservice.messaging;

import com.edtech.sessionservice.domain.ReservationOutboxEvent;
import com.edtech.sessionservice.service.ReservationOutboxService;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.kafka.enabled", havingValue = "true", matchIfMissing = true)
public class ReservationOutboxRelay {

    private final ReservationOutboxService outboxService;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final String topic;

    public ReservationOutboxRelay(ReservationOutboxService outboxService,
                                  KafkaTemplate<String, String> kafkaTemplate,
                                  @Value("${app.kafka.reservation-events-topic}") String topic) {
        this.outboxService = outboxService;
        this.kafkaTemplate = kafkaTemplate;
        this.topic = topic;
    }

    @Scheduled(fixedDelayString = "${app.kafka.outbox-poll-interval:1000}")
    public void publishPendingEvents() {
        for (ReservationOutboxEvent event : outboxService.pendingEvents()) {
            try {
                kafkaTemplate.send(topic, event.getSessionId().toString(), event.getPayload())
                        .get(10, TimeUnit.SECONDS);
                outboxService.markPublished(event.getId());
            } catch (Exception exception) {
                outboxService.recordFailure(event.getId(), exception);
            }
        }
    }
}
