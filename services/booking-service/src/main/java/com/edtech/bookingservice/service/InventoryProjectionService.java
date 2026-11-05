package com.edtech.bookingservice.service;

import com.edtech.bookingservice.domain.BookableSession;
import com.edtech.bookingservice.messaging.SessionInventoryEvent;
import com.edtech.bookingservice.repository.BookableSessionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InventoryProjectionService {

    private final BookableSessionRepository sessionRepository;

    public InventoryProjectionService(BookableSessionRepository sessionRepository) {
        this.sessionRepository = sessionRepository;
    }

    @Transactional
    public void apply(SessionInventoryEvent event) {
        if (event.schemaVersion() != 1) {
            throw new IllegalArgumentException("Unsupported session inventory schema version: "
                    + event.schemaVersion());
        }
        sessionRepository.findById(event.sessionId()).ifPresentOrElse(session -> {
            if (event.sessionVersion() > session.getSourceVersion()) {
                session.apply(event);
            }
        }, () -> sessionRepository.save(new BookableSession(event)));
    }
}