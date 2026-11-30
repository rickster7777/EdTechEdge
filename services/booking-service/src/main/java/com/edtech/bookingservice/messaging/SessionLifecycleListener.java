package com.edtech.bookingservice.messaging;

import com.edtech.bookingservice.service.BookingTransactionService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.kafka.enabled", havingValue = "true", matchIfMissing = true)
public class SessionLifecycleListener {

    private final ObjectMapper objectMapper;
    private final BookingTransactionService transactionService;

    public SessionLifecycleListener(ObjectMapper objectMapper, BookingTransactionService transactionService) {
        this.objectMapper = objectMapper;
        this.transactionService = transactionService;
    }

    @KafkaListener(topics = "${app.kafka.session-inventory-topic}", groupId = "${spring.kafka.consumer.group-id}")
    public void onSessionEvent(String payload) throws Exception {
        SessionInventoryEvent event = objectMapper.readValue(payload, SessionInventoryEvent.class);
        if (event.status() == SessionInventoryEvent.SourceSessionStatus.CANCELLED) {
            transactionService.cancelForSession(event.sessionId());
        }
    }
}
