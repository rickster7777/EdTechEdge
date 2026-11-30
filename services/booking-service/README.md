# Booking Service

Booking Service owns booking records, booking idempotency, student booking limits, recovery of incomplete booking workflows, and booking events. Session Service owns session details, seat availability, and temporary reservations. Booking Service communicates synchronously with Session Service for reservation and confirmation; it does not keep a local seat counter.

## Local development

Start the repository infrastructure from its root with `docker compose up -d`. The service listens on `http://127.0.0.1:8083` and uses PostgreSQL database `edtech_booking_service`. It calls User Service and Session Service through `USER_SERVICE_URL` and `SESSION_SERVICE_URL`.

Run the service with `mvn spring-boot:run` from this directory. The local `X-Test-Student-Id` header is only a development identity; it is not authentication and this service must not be exposed outside the local machine until the authentication and authorization phase is complete.

Create a booking with `POST /api/v1/bookings`, an `Idempotency-Key` header, an `X-Test-Student-Id` header, and a body containing `sessionId`. Browse published sessions at `GET /api/v1/sessions`; this endpoint proxies the Session Service catalog. Read and cancel bookings through the corresponding `/api/v1/bookings` endpoints. The active-booking limit is configurable with `MAX_ACTIVE_BOOKINGS` (default `3`).

Schema changes are managed by Flyway. The architecture migration intentionally drops prototype Booking inventory and booking data, but leaves Docker volumes intact. Booking records and idempotency state are stored locally; Session Service owns all seat counters. Booking status changes and their outbox events commit in the same local transaction. Pending booking workflows are retried using the same reservation request ID. The current `X-Test-Student-Id` header is only a local development identity, not authentication.