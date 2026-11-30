# EdTechEdge local stack

This repository contains independent User, Session, and Booking Spring Boot services. The local Compose stack provides Kafka and PostgreSQL and starts all three services, each with a separate database. All published HTTP ports bind to `127.0.0.1`; the current test identity headers are not authentication, so do not expose these APIs to a network or production.

## Start locally

Install Docker Desktop, then from the repository root run:

```powershell
docker compose up --build
```

The stack exposes User Service on `http://127.0.0.1:8081`, Session Service on `http://127.0.0.1:8082`, and Booking Service on `http://127.0.0.1:8083`. Kafka is available to host tools at `localhost:9092`; services use the internal broker address `kafka:29092`. PostgreSQL listens on `localhost:5432` and initializes `edtech_user_service`, `edtech_session_service`, and `edtech_booking_service`.

Set `POSTGRES_PASSWORD` before starting the stack to override the local-only default. Persistent named volumes keep database and Kafka data between restarts. To remove the volumes and all local data, use `docker compose down -v`.

## Booking flow

Session Service is the source of truth for session details and seat availability. It atomically decrements `available_seats` when it creates a temporary reservation, then expires or confirms/releases that reservation in its own database. Booking Service validates the student with User Service, calls Session Service synchronously to reserve and confirm a seat, and stores the booking record without maintaining a local seat counter. Its pending-workflow recovery retries idempotently after partial failures.

Create a booking at `POST /api/v1/bookings` with `X-Test-Student-Id`, `Idempotency-Key`, and a JSON `sessionId`. `GET /api/v1/sessions` proxies the published catalog from Session Service. Session and Booking use transactional outboxes for asynchronous events; those events do not replace synchronous reservation responses. The initial workflow is payment-free; Payment Service integration is a future capability, while expiring holds provide the reservation boundary needed for it.

The Booking Service migration discards the prototype's local session inventory and booking rows, as selected for this architecture change. It does not remove PostgreSQL or Kafka volumes. The local Kafka topics have three partitions and one replica; these are single-broker development defaults, not a production availability configuration.

## Tests

```powershell
mvn -q -f services/user-service/pom.xml test
mvn -q -f services/session-service/pom.xml test
mvn -q -f services/booking-service/pom.xml test
```

Booking and Session include PostgreSQL concurrency tests using Testcontainers. Those tests require Docker; without a Docker engine, they are skipped. The remaining integration tests use isolated H2 databases.