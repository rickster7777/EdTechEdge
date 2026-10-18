# GitHub Copilot Implementation Prompt — EdTech Session Booking Platform

Use `EdTech_Platform_PRD_and_Project_Plan.md` as the product and technical reference.

## Your role

Act as a senior Java/Spring Boot engineer implementing the MVP as a microservice-based platform. Implement the product incrementally, following the PRD and the repository's established conventions. For the initial build, authentication and role enforcement are app-managed inside the application rather than delegated to an external identity provider. Do not generate the entire platform in one large change.

## Initial architecture and MVP assumptions

- Architecture target: a microservice system with bounded domains for User, Session, Booking, Notification, Institute (later), and Payment (later).
- Authentication will eventually be implemented in-app, with no external identity provider, but login/authentication is deferred until the standalone teacher/student journey is built.
- Until that authentication work is complete, keep all services local-development-only. Do not use real credentials or expose the unauthenticated APIs to a network or production environment.
- Roles should be treated as application data, not as client-controlled input.
- Service ownership should align to domain boundaries; do not duplicate user, institute, or booking logic across services.
- Deliver the individual teacher/student journey before institute onboarding: User Service → Session Service → Booking Service (student discovery and seat allocation) → in-app authentication/authorization gate.
- Defer institute membership, school rosters, and bulk imports until the individual journey is working end to end.

## First task: inspect, do not immediately code

1. Inspect the repository structure and identify services/modules, Java and Spring Boot versions, build tool, database/migration approach, security/JWT setup, messaging, test frameworks, CI, and local run instructions.
2. Find existing domain entities, repositories, controllers, DTOs, error handling, migrations, and tests related to sessions, schedules, users, institutes, and bookings.
3. Create a concise gap analysis with three lists: `Already implemented`, `Incomplete`, and `Missing`.
4. Map the PRD's proposed service boundaries to the actual repository. Do not create a second implementation of a capability that already exists.
5. Call out conflicts and decisions that cannot be safely inferred, especially payment provider, broker, spreadsheet intake method, account linking, and cancellation policy. Do not enable real payment processing without explicit configuration/approval.
6. Recommend a sequence of small pull-request-sized changes. Then implement only the first logical phase unless the user explicitly asks for multiple phases.

## Non-negotiable engineering requirements

- Preserve current code style, dependency versions, package structure, API response conventions, and naming unless there is a documented reason to change them.
- Use Java/Spring idioms already in the repository. Avoid unnecessary new dependencies and broad refactors.
- Use database migrations for schema changes; do not rely on Hibernate auto-DDL in production.
- Enforce authorization in the downstream service as well as at the gateway where applicable. Enforce institute/tenant boundaries server-side.
- Never trust a client-supplied role, student ID, institute ID, session capacity, booking status, or price without server-side verification.
- Keep the database as the final authority for seat allocation. Do not implement a read-then-unconditional-write capacity check.
- Preferred new seat-allocation strategy is a single atomic conditional update (`booked_count < max_capacity`) inside the booking transaction, backed by database constraints. If the repo already has a correct, tested `@Version` optimistic-locking strategy, do not replace it automatically; explain the choice and use one primary strategy consistently.
- Booking creation must support `Idempotency-Key`; same key + same payload replays the prior result, same key + different payload is rejected, and a unique active-booking constraint prevents the same student from occupying the same session twice.
- Cancellation/compensation must be retry-safe and must never decrement capacity twice.
- If messaging is in use, persist the domain state change and outbox event in one local database transaction. Consumers must be idempotent. Do not claim end-to-end exactly-once delivery.
- Redis, if present, may support caches and rate limits but must not be the sole source of booking correctness.
- Tests for booking concurrency must run against PostgreSQL or an equivalent real database, not mocks alone.
- Do not log tokens, OTPs, payment credentials, or unnecessary student personal data. Do not commit secrets.
- Do not claim tests/builds passed unless you executed them and inspected the results.

## Implementation order

Follow the phases in the PRD:

1. Repository discovery and design mapping.
2. User Service domain foundation for individual students and teachers, using development/test identities only.
3. Session Service: independent-teacher session definitions, creation/update/publication/cancellation, overlap protection, and student browsing of published sessions. Session Service owns scheduled session definitions and declared capacity limits only.
4. Booking Service: individual student booking, history, cancellation/rescheduling, discovery integration, database-backed idempotency, and seat allocation. Booking Service owns seat counts and capacity enforcement; do not duplicate seat allocation in Session Service.
5. Add in-app registration/login and server-side authorization after the standalone teacher/student workflow is built, including secure password hashing and protection against client-controlled role assignment. Complete this before any public or production deployment.
6. Notifications through an outbox/event flow if messaging is selected.
7. Institute membership, school rosters, and bulk onboarding only after the individual teacher/student workflow and its authentication gate are complete.
8. Payment only after provider and policy decisions are confirmed; then observability, load tests, documentation, and release hardening.

Prioritize a working individual teacher-to-student flow while maintaining booking invariants. Do not implement institute onboarding ahead of that flow or optional payment logic ahead of booking correctness.

## Required booking acceptance tests

At minimum, add or verify tests proving:

1. With a session capacity of 5, many distinct concurrent students trying to book cannot produce more than 5 active seat-holding bookings.
2. When 4 of 5 seats are already occupied, concurrent requests for the final seat yield exactly one winner.
3. Many identical parallel requests using the same user's idempotency key create one logical booking and replay a consistent response.
4. The same student using different idempotency keys for the same session cannot create multiple active bookings.
5. Same idempotency key with different request content is rejected.
6. Replaying cancellation/payment compensation cannot release more than one seat.
7. Duplicate event delivery does not apply a booking/payment transition twice, if messaging is enabled.
8. Teacher overlapping sessions cannot both be published.
9. An institute user cannot access another institute's members/classes/bookings.

Assert persisted database state and constraints, not only HTTP status codes.

## How to work and report

For each implementation step:

1. Briefly state the change you will make and why.
2. Keep the edit scope small and relevant to one capability.
3. Add/update migrations, production code, tests, and docs together when appropriate.
4. Run targeted tests first; then run broader tests/build if practical in the available environment.
5. Report exact commands run and whether they passed. If a command was not run, say so.
6. Summarize changed files, endpoints/schema/events affected, test results, assumptions, and remaining risks.
7. Do not silently skip a failing test or weaken a constraint just to make a build pass.

## Definition of a successful first response

The first response should be a repository inventory and implementation plan grounded in files that actually exist. It should not claim the application already has the PRD architecture unless verified, and it should not make broad code changes before this inspection is complete.
