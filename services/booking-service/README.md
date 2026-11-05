# Booking Service

Booking Service owns local bookable-session inventory, reservations, seat allocation, and idempotency records. It consumes versioned session inventory events from Kafka and never reads Session Service tables.

## Local development

Start the repository infrastructure from its root with `docker compose up -d`. The service listens on `http://127.0.0.1:8083`, uses PostgreSQL database `edtech_booking_service`, and consumes `edtech.session-inventory.v1`.

Run the service with `mvn spring-boot:run` from this directory. The local `X-Test-Student-Id` header is only a development identity; it is not authentication and this service must not be exposed outside the local machine until the authentication and authorization phase is complete.

Create a booking with `POST /api/v1/bookings`, an `Idempotency-Key` header, an `X-Test-Student-Id` header, and a body containing `sessionId`. Browse eligible sessions at `GET /api/v1/sessions`; read and cancel bookings through the corresponding `/api/v1/bookings` endpoints.

Schema changes are managed by Flyway. Booking outcomes, idempotency records, and seat counters are committed in one PostgreSQL transaction. Session event delivery is at least once; this consumer ignores duplicate and stale session versions. Failed event handling retries and then routes the message to the `.DLT` topic.