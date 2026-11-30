# Session Service

Standalone Spring Boot 3.3.5 / Java 21 service for independent-teacher session definitions. It follows the User Service build and dependency conventions.

## Local-only safety

The service binds to `127.0.0.1:8082`. Do not change this or expose the unauthenticated development API to a network or production environment. Until the in-app authentication gate is complete, write operations require the local test identity header `X-Test-Teacher-Id` (a UUID). This header is a development-only identity mechanism, not authentication.

## Database

The service owns a separate PostgreSQL database named `edtech_session_service` and uses the existing `edtech` database user convention. Set `DB_PASSWORD` in the local process environment before launch; the fallback is only for local development. PostgreSQL is the default runtime database. Flyway applies versioned schema migrations and Hibernate validates the resulting schema. Tests use isolated H2 with PostgreSQL compatibility mode.

## Session and reservation events

Session publication, edits while published, unpublishing, and cancellation write a versioned session event to `session_outbox_events`. Reservation holds, confirmations, expirations, and releases write events to `reservation_outbox_events` in the same transaction as their state changes. Scheduled relays publish the respective topics `edtech.session-inventory.v1` and `edtech.reservation-events.v1`. Delivery is at least once; consumers must tolerate duplicates. Failed events remain in the outbox with retry details.

Session Service is the source of truth for available seats. It atomically decrements `available_seats` when it creates a hold, releases that seat exactly once when a hold expires or is released, and does not automatically expire confirmed reservations. The five-minute hold duration and expiration polling interval are configurable.

## Run and test

From this directory:

```powershell
$env:DB_PASSWORD = "<local database password>"
mvn spring-boot:run
mvn test
```

For the full local stack, start from the repository root with `docker compose up --build`. It binds service ports to loopback only. The Compose default database password is for local development only; set `POSTGRES_PASSWORD` to a non-default value for a shared development environment.

## API

All routes are rooted at `/api/v1/sessions`.

- `POST /sessions` creates a draft; requires `X-Test-Teacher-Id`.
- `GET /sessions/{id}` returns a published session publicly; drafts/cancelled sessions are visible only to their owner.
- `GET /sessions` browses published sessions. `?teacherId=<uuid>` returns that teacher's sessions only when the matching test identity header is supplied.
- `PUT /sessions/{id}` replaces editable session fields; requires the owner test identity.
- `POST /sessions/{id}/publish`, `POST /sessions/{id}/unpublish`, and `DELETE /sessions/{id}` manage publication/cancellation.

The create/update body contains title, description, `sessionType` (`ONE_TO_ONE` or `GROUP`), capacity, `startAt`, `endAt`, and an IANA `timeZone`. Timestamps must include an offset, e.g. `2030-01-15T10:00:00-05:00`; the offset is validated against the supplied zone and stored as an absolute UTC instant alongside the zone identifier. One-to-one capacity is fixed at 1; group capacity is 1–5. Session responses include `availableSeats`.

The internal reservation API is rooted at `/internal/reservations`. `POST /internal/reservations` creates an idempotent hold using `reservationRequestId`, `bookingId`, `sessionId`, and `studentId`; `POST /{reservationId}/confirm` confirms a valid hold; `POST /{reservationId}/release` releases an active reservation. `GET /by-request/{reservationRequestId}` supports workflow reconciliation. The equivalent `/api/v1/internal/reservations` paths remain available for local compatibility.

Booking Service coordinates reservations synchronously and never stores a local seat counter. Cancellation of a session releases its active reservations; Booking Service receives the session-cancellation event and updates affected booking records asynchronously.

Published intervals use half-open overlap semantics (`existing.start < requested.end && existing.end > requested.start`), so adjacent sessions are allowed. Mutations acquire a database-backed pessimistic lock row per teacher before checking overlaps. PostgreSQL uses atomic `INSERT ... ON CONFLICT DO NOTHING` for first-time lock rows; H2 tests use its atomic `MERGE` equivalent. This avoids concurrent first-time requests racing to create an unlocked schedule.
