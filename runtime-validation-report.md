# Runtime Validation Report

**Generated**: 2026-11-29T14:26:04+05:30
**Target**: C:\Users\rishav\Desktop\EdTechEdge

## Summary

| Step | Status | Exit Code | Details |
|------|--------|-----------|---------|
| Session Service test suite | PASS | 0 | `mvn test`: 10 passed, 0 failed, 1 PostgreSQL Testcontainers test skipped |
| Booking Service test suite | PASS | 0 | `mvn test`: 6 passed, 0 failed, 2 PostgreSQL Testcontainers tests skipped |
| E2E browser tests | N/A | n/a | API-only REST services; browser E2E not required |

**Overall**: NEEDS_SIGNOFF

## Environment

- Java: AVAILABLE - Java 21.0.5
- Maven: AVAILABLE - Maven 3.9.11
- Node.js: AVAILABLE - v14.15.0
- Docker CLI: AVAILABLE - Docker Engine 29.8.0, Linux daemon; active CLI context `desktop-linux`
- Testcontainers: UNAVAILABLE - Java Docker client receives HTTP 400 with an empty daemon-info response over the Windows named pipe
- Testcontainers dependency: 1.19.8 (docker-java 3.3.6)
- Infra tier: FALLBACK(H2/in-memory) because Testcontainers cannot connect
- Browser tier: SKIPPED because these are API-only REST services

## Fix Applied During Verification

The Session reconciliation lookup called a request-sensitive overload without a request. A direct `findOptionalByRequestId(String)` overload was added so expired/cancelled reservation reconciliation can return existing reservations.

## Test Evidence

- `services/session-service/target/surefire-reports`
- `services/booking-service/target/surefire-reports`

## Known Gaps

- PostgreSQL-specific concurrency tests remain skipped because Testcontainers cannot connect to the active Docker Desktop daemon:
  - `PostgresSessionOverlapTest.concurrentOverlappingPublicationsHaveOneWinnerInPostgres`
  - `PostgresBookingConcurrencyTest.concurrentRequestsCannotExceedStudentBookingLimit`
  - `PostgresBookingConcurrencyTest.parallelRetriesWithSameIdempotencyKeyCreateOneLogicalBooking`
- H2 exercised the application workflows and API contracts, but it does not provide PostgreSQL concurrency fidelity.
- Attempts to point Testcontainers at `npipe:////./pipe/dockerDesktopLinuxEngine` and pin `DOCKER_API_VERSION=1.44` still returned HTTP 400.
- Ubuntu-24.04 under WSL has no `/var/run/docker.sock`; Docker Desktop WSL integration is not currently available to that distro.
