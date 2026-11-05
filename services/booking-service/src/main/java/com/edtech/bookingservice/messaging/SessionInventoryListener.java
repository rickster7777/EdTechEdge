package com.edtech.bookingservice.messaging;

import com.edtech.bookingservice.service.InventoryProjectionService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.kafka.enabled", havingValue = "true", matchIfMissing = true)
public class SessionInventoryListener {

    private final ObjectMapper objectMapper;
    private final InventoryProjectionService projectionService;

    public SessionInventoryListener(ObjectMapper objectMapper, InventoryProjectionService projectionService) {
        this.objectMapper = objectMapper;
        this.projectionService = projectionService;
    }

    @KafkaListener(topics = "${app.kafka.session-inventory-topic}", groupId = "${spring.kafka.consumer.group-id}")
    public void onInventoryEvent(String payload) throws Exception {
        projectionService.apply(objectMapper.readValue(payload, SessionInventoryEvent.class));
    }
}