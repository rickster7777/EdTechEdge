package com.edtech.bookingservice.messaging;

import com.edtech.bookingservice.domain.BookingOutboxEvent;
import com.edtech.bookingservice.service.BookingOutboxService;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.kafka.enabled", havingValue = "true", matchIfMissing = true)
public class BookingOutboxRelay {

    private final BookingOutboxService outboxService;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final String topic;

    public BookingOutboxRelay(BookingOutboxService outboxService, KafkaTemplate<String, String> kafkaTemplate,
                              @Value("${app.kafka.booking-events-topic}") String topic) {
        this.outboxService = outboxService;
        this.kafkaTemplate = kafkaTemplate;
        this.topic = topic;
    }

    @Scheduled(fixedDelayString = "${app.kafka.outbox-poll-interval:1000}")
    public void publishPendingEvents() {
        for (BookingOutboxEvent event : outboxService.pendingEvents()) {
            try {
                kafkaTemplate.send(topic, event.getBookingId().toString(), event.getPayload())
                        .get(10, TimeUnit.SECONDS);
                outboxService.markPublished(event.getId());
            } catch (Exception exception) {
                outboxService.recordFailure(event.getId(), exception);
            }
        }
    }
}
