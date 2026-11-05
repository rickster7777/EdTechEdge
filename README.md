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

Create and publish an eligible session through Session Service using `X-Test-Teacher-Id`. Session Service writes the inventory update and outbox row atomically, then its relay publishes the event to `edtech.session-inventory.v1`. Booking Service consumes it into its own inventory before the session appears in discovery. Create bookings at `POST /api/v1/bookings` with `X-Test-Student-Id`, `Idempotency-Key`, and a JSON `sessionId`.

The local Kafka topic has three partitions and one replica. Booking consumes inventory updates idempotently and rejects stale session versions. Failed consumer messages are retried and then sent to `edtech.session-inventory.v1.DLT`. These settings are local single-broker defaults, not a production Kafka availability configuration.

## Tests

```powershell
mvn -q -f services/user-service/pom.xml test
mvn -q -f services/session-service/pom.xml test
mvn -q -f services/booking-service/pom.xml test
```

Booking and Session include PostgreSQL concurrency tests using Testcontainers. Those tests require Docker; without a Docker engine, they are skipped. The remaining integration tests use isolated H2 databases.