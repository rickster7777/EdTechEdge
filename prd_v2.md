# Product Requirements Document (PRD)
# Teacher–Student Session Booking Platform

**Document Version:** 1.0  
**Project Type:** Microservices-based application  
**Initial Development Scope:** User Service, Session Service, Booking Service

---

# 1. Product Overview

## 1.1 Product Description

The application is a teacher-student session booking platform.

Teachers can register, create and publish learning sessions. Students can browse published sessions, view session details and reserve seats.

The platform will eventually support payments, cancellations, refunds, rescheduling, notifications, reviews and booking history.

The application will be developed using a microservices architecture. Each microservice will own its business logic and database and communicate with other services through APIs and asynchronous events where appropriate.

## 1.2 Primary Users

### Teacher
- Create and manage a profile.
- Create learning sessions.
- Publish and update sessions.
- Specify session date, time, duration, price and available seats.
- View bookings for their sessions.

### Student
- Create and manage a profile.
- Browse published sessions.
- View session details and teacher information.
- Book available sessions.
- View booking history.
- Eventually cancel and reschedule bookings.

---

# 2. Technology and Architecture

Use the existing technology stack and project conventions wherever possible.

Expected technology direction:

- Java 21
- Spring Boot 3.x
- Spring Data JPA
- PostgreSQL
- REST APIs for synchronous communication
- Apache Kafka for asynchronous communication when required
- Docker for local development
- Flyway or the existing database migration solution
- JUnit 5 and Mockito for testing
- OpenAPI/Swagger for API documentation

**Important:** Before implementing anything, inspect the existing repository, its modules, dependencies, configurations, coding conventions and current implementation.

Do not recreate existing services or replace working implementations without a clear reason.

# 3. Microservices Architecture

The application will have the following planned services.

| Microservice | Initial implementation |
|---|---|
| User Service | Yes |
| Session Service | Yes |
| Booking Service | Yes |
| Auth Service | Future |
| Payment Service | Future |
| Notification Service | Future |
| Review Service | Future |

## 3.1 Service Responsibilities

### User Service

Responsible for:
- Student profiles.
- Teacher profiles.
- User information.
- User type (STUDENT or TEACHER).
- Profile updates.
- Retrieving user information required by other services.

The User Service owns its own database.

### Session Service

Responsible for:
- Creating sessions.
- Updating sessions.
- Publishing sessions.
- Managing session availability.
- Temporary seat reservations.
- Reservation expiration.
- Confirming and releasing reservations.
- Providing published sessions for student discovery.

The Session Service is the source of truth for session information and seat availability.

The Session Service owns its own database.

### Booking Service

Responsible for:
- Creating bookings.
- Maintaining booking status.
- Enforcing student booking limits.
- Maintaining booking history.
- Managing booking-related business rules.
- Coordinating reservations with Session Service.
- Future cancellation and rescheduling workflows.

The Booking Service owns its own database.

### Future Services

**Auth Service**
- Registration authentication.
- Login.
- JWT generation and validation.
- Role-based access control.

**Payment Service**
- Third-party payment gateway integration.
- Payment transactions.
- Refund transactions.
- Payment status tracking.

**Notification Service**
- Email notifications.
- SMS notifications.
- WhatsApp notifications.
- Booking and cancellation notifications.

**Review Service**
- Student reviews.
- Teacher ratings.
- Session feedback.
- Review eligibility validation.

# 4. Database Ownership

Each microservice must have its own database.

Suggested initial databases:

- `user_db`
- `session_db`
- `booking_db`

Future databases:

- `auth_db`
- `payment_db`
- `notification_db`
- `review_db`

Rules:

1. A service must never directly access another service's database.
2. Cross-service information must be retrieved through APIs or events.
3. Each service is responsible for its own database migrations.
4. Avoid distributed database transactions.
5. Use service-owned data and explicit API contracts.

# 5. Core Functional Requirements

## 5.1 User Management

The initial User Service must support:

- Creating a student profile.
- Creating a teacher profile.
- Retrieving user details.
- Updating user details.
- Identifying whether a user is a student or teacher.

Suggested user fields:

- userId
- firstName
- lastName
- email
- phoneNumber
- userType
- profileImage
- createdAt
- updatedAt

Example user:

```json
{
  "userId": 80,
  "firstName": "John",
  "lastName": "Doe",
  "email": "john@example.com",
  "userType": "STUDENT"
}
```

Suggested endpoints:

```http
POST /api/users
GET /api/users/{userId}
PUT /api/users/{userId}
```

Do not implement password storage or a custom authentication mechanism inside User Service. Authentication will be introduced through a separate Auth Service.

For initial local development, use a clearly identified development-only identity mechanism. Never treat an arbitrary client-supplied studentId or teacherId as trusted production identity.

## 5.2 Session Management

Teachers must be able to create and manage learning sessions.

A session should contain:

- sessionId
- teacherId
- title
- description
- category
- date
- startTime
- endTime or durationMinutes
- price
- totalSeats
- availableSeats
- status
- createdAt
- updatedAt

Possible session statuses:

- DRAFT
- PUBLISHED
- CANCELLED
- COMPLETED

### Create Session

Endpoint:

```http
POST /api/sessions
```

Request:

```json
{
  "title": "Java Programming",
  "description": "Learn Java fundamentals",
  "category": "PROGRAMMING",
  "date": "2026-12-10",
  "startTime": "10:00",
  "durationMinutes": 60,
  "price": 500,
  "totalSeats": 5
}
```

Response:

```json
{
  "sessionId": 101,
  "teacherId": 25,
  "title": "Java Programming",
  "status": "DRAFT",
  "totalSeats": 5,
  "availableSeats": 5
}
```

### Publish Session

Endpoint:

```http
PATCH /api/sessions/{sessionId}/publish
```

Only the owning teacher should be allowed to publish the session.

Once published, the session becomes visible to students.

### Browse Sessions

Endpoint:

```http
GET /api/sessions?status=PUBLISHED
```

Support pagination and sorting.

Optional filters:

- category
- teacherId
- date
- price range
- availability

Only published and bookable sessions should appear in normal student discovery results.

### Session Details

Endpoint:

```http
GET /api/sessions/{sessionId}
```

Return session details, teacher reference and current availability.

# 6. Booking Management

Booking Service is responsible for the complete booking record and booking lifecycle.

## 6.1 Booking Process

The booking process must use temporary seat reservations to prevent overselling and support future payment integration.

The initial implementation will not require payment.

### Complete Initial Booking Flow

**Step 1: Student requests a booking**

Frontend calls:

```http
POST /api/bookings
Idempotency-Key: unique-request-id
```

Request:

```json
{
  "sessionId": 101
}
```

Booking Service must:

1. Identify the student from the trusted request context.
2. Validate that the student exists.
3. Check whether the request has already been processed.
4. Check the student's active booking limit.
5. Check whether the student already has an active booking for the same session.
6. Start the reservation workflow.

The maximum active booking limit should be configurable. Use 3 as the initial default.

Do not hardcode the limit throughout the application.

**Step 2: Booking Service requests a seat reservation**

Booking Service communicates synchronously with Session Service.

Internal endpoint:

```http
POST /internal/reservations
```

Request:

```json
{
  "bookingId": "501",
  "sessionId": 101,
  "studentId": 80,
  "reservationRequestId": "unique-reservation-request-id"
}
```

Session Service must:

1. Validate that the session exists.
2. Validate that it is published.
3. Check that the session has not started.
4. Check seat availability.
5. Atomically reserve one seat.
6. Create a temporary reservation.
7. Return the reservation information.

Example response:

```json
{
  "reservationId": 9001,
  "bookingId": "501",
  "sessionId": 101,
  "studentId": 80,
  "status": "HELD",
  "expiresAt": "2026-12-10T09:45:00"
}
```

Use a configurable reservation duration. Five minutes is the initial default.

**Step 3: Save booking**

After receiving the successful reservation response, Booking Service saves a booking record.

Example:

```json
{
  "bookingId": 501,
  "studentId": 80,
  "sessionId": 101,
  "reservationId": 9001,
  "bookingStatus": "PENDING",
  "createdAt": "2026-11-28T19:40:00"
}
```

**Step 4: Confirm reservation**

Booking Service requests confirmation from Session Service.

Endpoint:

```http
POST /internal/reservations/{reservationId}/confirm
```

Session Service must verify that the reservation is still HELD and has not expired.

If successful, it changes the reservation status to CONFIRMED.

**Step 5: Confirm booking**

After successful reservation confirmation, Booking Service updates its booking record:

```json
{
  "bookingId": 501,
  "studentId": 80,
  "sessionId": 101,
  "reservationId": 9001,
  "bookingStatus": "CONFIRMED"
}
```

The initial payment-free booking workflow is now complete.

The booking workflow must support retries and recovery if one service fails between these operations.

Do not assume that two separate service database transactions are atomic.

## 6.2 Booking Statuses

Initial booking statuses:

- PENDING
- CONFIRMED
- CANCELLED
- EXPIRED

Future statuses may include:

- RESCHEDULED

Keep booking status separate from payment status.

Payment Service will own payment and refund statuses when introduced.

## 6.3 Booking APIs

Create booking:

```http
POST /api/bookings
```

Get booking:

```http
GET /api/bookings/{bookingId}
```

Get student's bookings:

```http
GET /api/bookings/student/{studentId}
```

Get teacher's session bookings:

```http
GET /api/bookings/session/{sessionId}
```

The endpoints must support pagination where collections are returned.

Apply authorization and ownership checks when Auth Service is introduced.

# 7. Concurrency and Seat Availability

Concurrency protection is a critical requirement.

Example:

A session has 1 available seat.

Two students submit booking requests simultaneously.

Only one student must successfully reserve the seat.

The Session Service must use an atomic database operation.

Example SQL:

```sql
UPDATE sessions
SET available_seats = available_seats - 1
WHERE session_id = :sessionId
  AND status = 'PUBLISHED'
  AND available_seats > 0;
```

The reservation should only be created if the update affects exactly one row.

If zero rows are updated, return a conflict response.

Requirements:

- Never rely only on a Java availability check.
- Protect seat allocation at the database level.
- Use transactions for reservation creation and seat decrement.
- Ensure that concurrent requests cannot oversell seats.
- Ensure that a reservation is not counted twice.
- Release seats exactly once when reservations expire or are explicitly released.
- Make reservation operations idempotent.

The database must remain the source of truth for seat availability.

# 8. Temporary Reservation Management

Session Service owns the reservation lifecycle.

Suggested reservation fields:

- reservationId
- reservationRequestId
- bookingId
- sessionId
- studentId
- status
- expiresAt
- createdAt
- updatedAt

Reservation statuses:

- HELD
- CONFIRMED
- EXPIRED
- RELEASED

Requirements:

1. A successful reservation temporarily holds one seat.
2. A HELD reservation has an expiry timestamp.
3. A background worker identifies expired reservations.
4. Expired reservations release their seats.
5. CONFIRMED reservations must not expire automatically.
6. A reservation must not be confirmed after expiry.
7. Reservation confirmation and expiration must not race and produce inconsistent results.
8. Repeated reservation requests with the same reservationRequestId must not create additional reservations.

Seat release and reservation status changes must happen atomically inside Session Service.

The expiry worker should process records safely even if multiple application instances are running.

Use appropriate database locking or conditional updates to prevent duplicate seat releases.

# 9. Student Booking Limits

The initial maximum active booking limit is 3 per student.

The limit should be configurable.

For the initial version, define active bookings as:

- PENDING bookings with a valid reservation.
- CONFIRMED bookings.

Exclude:

- CANCELLED
- EXPIRED

Requirements:

1. Check the limit before accepting a new booking.
2. Prevent a student from booking the same session more than once while an active booking exists.
3. Enforce the limit under concurrent requests.
4. Two simultaneous requests must not allow the student to exceed the limit.
5. Do not rely exclusively on a normal application-level count followed by an insert.

Design an appropriate database-backed concurrency strategy for enforcing this rule.

# 10. Asynchronous Communication and Events

Use Kafka for asynchronous business events where it adds value.

Do not introduce asynchronous messaging for every service interaction.

Synchronous HTTP is appropriate when an immediate response is needed.

## 10.1 Session Events

Session Service publishes events such as:

```json
{
  "eventId": "evt-1001",
  "eventType": "SessionPublished",
  "sessionId": 101,
  "teacherId": 25,
  "occurredAt": "2026-11-28T19:30:00"
}
```

Potential consumers:

- Search Service
- Notification Service
- Analytics Service

## 10.2 Reservation Events

Session Service may publish:

`SeatReserved`

```json
{
  "eventId": "evt-1002",
  "eventType": "SeatReserved",
  "reservationId": 9001,
  "bookingId": 501,
  "sessionId": 101,
  "studentId": 80,
  "expiresAt": "2026-12-10T09:45:00"
}
```

`SeatReservationExpired`

```json
{
  "eventId": "evt-1003",
  "eventType": "SeatReservationExpired",
  "reservationId": 9001,
  "bookingId": 501,
  "sessionId": 101
}
```

`SeatReservationReleased`

```json
{
  "eventId": "evt-1004",
  "eventType": "SeatReservationReleased",
  "reservationId": 9001,
  "bookingId": 501,
  "sessionId": 101
}
```

## 10.3 Booking Events

Booking Service publishes:

`BookingConfirmed`

```json
{
  "eventId": "evt-2001",
  "eventType": "BookingConfirmed",
  "bookingId": 501,
  "studentId": 80,
  "teacherId": 25,
  "sessionId": 101
}
```

Potential consumers:

- Notification Service
- Analytics Service
- Future Payment-related workflows where applicable

## 10.4 Transactional Outbox

Implement the Transactional Outbox pattern for reliable event publishing.

Requirements:

1. Save the business database change and outbox event in the same local database transaction.
2. A publisher reads pending outbox records.
3. Publish events to Kafka.
4. Mark successfully published records.
5. Retry failed publishing attempts.
6. Handle the possibility of duplicate event delivery.
7. Consumers must process events idempotently using eventId.

Do not claim exactly-once processing across multiple services.

Kafka consumers must be designed for at-least-once delivery.

For the initial booking flow, synchronous reservation and confirmation responses are authoritative. Events should not replace the direct response to a command.

# 11. Failure Handling and Recovery

The system must handle partial failures between services.

### Scenario A: Session Service cannot reserve a seat

- Booking Service must not confirm the booking.
- Return an appropriate error to the student.
- Do not create a confirmed booking.

### Scenario B: Reservation succeeds, Booking Service fails before saving

- The reservation remains temporarily HELD.
- Session Service expires and releases it after the configured timeout.
- Booking Service must support recovery of incomplete workflows where applicable.

### Scenario C: Booking Service saves PENDING, but confirmation request fails

- Do not assume the reservation was confirmed.
- Keep the booking in a recoverable pending state.
- Retry safely.
- Reconcile the reservation status with Session Service.
- Avoid duplicate reservations.

### Scenario D: Session Service confirms reservation, but Booking Service fails before updating its booking

- Booking Service must retry or reconcile the booking.
- Session Service must return the existing confirmed reservation for repeated confirmation requests.
- Do not allocate another seat.

### Scenario E: Kafka is unavailable

- Business transactions must not silently lose their corresponding outbox events.
- Keep outbox records pending.
- Retry publishing when Kafka becomes available.

### Scenario F: Duplicate requests

- Use idempotency keys.
- Return the existing result for repeated requests.
- Never create duplicate bookings or reservations for the same logical request.

Implement appropriate timeouts and controlled retries for inter-service HTTP calls.

Do not retry non-idempotent operations blindly.

# 12. Future Features — Architecture Must Support Them

These are planned capabilities. Do not implement their full business workflows during the initial development unless explicitly requested.

## 12.1 Cancellation

Booking Service will own cancellation decisions and booking status.

Session Service will release the associated seat.

Future workflow:

1. Student requests cancellation.
2. Booking Service validates cancellation eligibility and policy.
3. Session Service releases the seat.
4. Booking Service updates booking status to CANCELLED.
5. Payment Service processes a refund if applicable.
6. Notification Service informs the student and teacher.

## 12.2 Refunds

Payment Service will own payment and refund records.

Booking Service owns the booking status.

Payment and refund statuses must be separate from booking status.

Example:

```json
{
  "bookingStatus": "CANCELLED",
  "paymentStatus": "PAID",
  "refundStatus": "PENDING"
}
```

A booking can be cancelled even when the refund is still being processed.

The payment provider's response must be handled reliably, including webhook retries and duplicate notifications.

## 12.3 Rescheduling

Booking Service owns the rescheduling business workflow.

Future workflow:

1. Student requests a new session.
2. Booking Service validates eligibility.
3. Session Service temporarily reserves a seat in the new session.
4. Once the new reservation is secured, the old reservation is released.
5. Booking Service updates the booking to reflect the new session.
6. Notifications are sent.

Do not release the original seat before the new seat has been successfully secured.

## 12.4 Booking History

Booking Service must preserve booking records and relevant lifecycle information.

Do not physically delete bookings simply because they are cancelled or expired.

Future history should support:

- Original booking.
- Booking confirmation.
- Cancellation.
- Rescheduling.
- Relevant timestamps.
- Associated session information.

Consider a booking history or audit table rather than relying only on the current booking status.

## 12.5 Student Booking Limits

Keep the booking limit configurable.

Future requirements may include:

- Maximum active bookings.
- Maximum bookings per day or week.
- Teacher-specific booking restrictions.
- Policy-based booking limits.

## 12.6 Payment Integration

Payment Service will integrate with an external payment provider.

Booking Service must not directly communicate with the payment gateway.

The future payment workflow should use temporary reservations to give students a limited checkout window.

Only after payment succeeds and the reservation is successfully confirmed should the booking become CONFIRMED.

Payment failure or expiry must result in a safe reservation release and appropriate booking status.

## 12.7 Reviews

Review Service will eventually allow students to review completed sessions.

Review eligibility must be verified using booking information from Booking Service.

# 13. API Design Standards

All services should follow consistent API conventions.

- Use appropriate HTTP methods.
- Return appropriate HTTP status codes.
- Use DTOs rather than exposing JPA entities.
- Validate incoming request bodies.
- Use a consistent error response format.
- Include pagination for collection endpoints.
- Document APIs using OpenAPI/Swagger.
- Use explicit request and response contracts.
- Avoid exposing internal database implementation details.
- Use versioned API paths if that matches the existing project convention.

Suggested error response:

```json
{
  "timestamp": "2026-11-28T19:30:00",
  "status": 409,
  "error": "CONFLICT",
  "code": "SESSION_FULL",
  "message": "No seats are currently available.",
  "path": "/api/bookings"
}
```

# 14. Non-Functional Requirements

## Reliability
- Prevent overselling.
- Handle partial service failures.
- Support retries and idempotency.
- Recover incomplete booking workflows.
- Avoid losing business events.

## Scalability
- Support multiple instances of each microservice.
- Use database connection pooling.
- Avoid unnecessary synchronous service chains.
- Support pagination and efficient queries.
- Monitor database lock contention and request latency.

## Security
- Prepare service boundaries for future JWT authentication.
- Enforce student/teacher ownership rules.
- Do not trust arbitrary IDs provided by clients.
- Do not expose internal service endpoints publicly.
- Do not store passwords in User Service.
- Never log passwords, tokens or sensitive payment information.

## Maintainability
- Follow clean architecture and separation of concerns.
- Keep business logic out of controllers.
- Use service-layer abstractions.
- Keep database entities separate from API DTOs.
- Avoid circular dependencies between services.
- Write meaningful unit and integration tests.

# 15. Initial Development Phases

## Phase 1 — Initial Core Development

Implement only:

1. User Service.
2. Session Service.
3. Booking Service.

Deliverables:

- Student and teacher profiles.
- Session creation.
- Session publishing.
- Session discovery.
- Temporary seat reservation.
- Atomic seat allocation.
- Booking creation.
- Booking confirmation.
- Booking history.
- Student booking limits.
- Reservation expiry and recovery.
- API documentation.
- Automated tests.

Do not implement third-party payments, production authentication, notification delivery or reviews in this phase.

Use development-only identity handling where required, clearly isolated so it can be replaced by Auth Service later.

## Phase 2 — Booking Lifecycle Extensions

Implement:

- Cancellation.
- Rescheduling.
- Cancellation policies.
- Booking history enhancements.
- More advanced student booking restrictions.

## Phase 3 — Additional Services

Introduce:

- Auth Service.
- JWT-based authentication and authorization.
- Notification Service.
- Payment Service and third-party payment gateway.
- Refund workflows.
- Review Service.

These services must integrate through clearly defined APIs and events without breaking the existing service boundaries.

# 16. Testing Requirements

Write tests for the following scenarios.

### User Service
- Create student.
- Create teacher.
- Retrieve profile.
- Update profile.
- Reject invalid input.

### Session Service
- Create session.
- Publish session.
- Retrieve published sessions.
- Reject invalid sessions.
- Reject unauthorized teacher operations once authentication exists.

### Booking Service
- Create booking successfully.
- Reject booking for unavailable session.
- Reject duplicate booking.
- Enforce student booking limit.
- Retrieve booking details.
- Retrieve booking history.

### Concurrency Tests

Critical scenarios:

**Scenario 1: One available seat, two students**

Expected:
- Exactly one successful reservation.
- One rejected reservation.
- Available seats never become negative.

**Scenario 2: Five available seats, ten students**

Expected:
- Exactly five successful reservations.
- Five rejected reservations.
- Final available seats equal zero.

**Scenario 3: Same student submits two simultaneous requests**

Expected:
- No duplicate active booking.
- Student booking limit is never exceeded.

**Scenario 4: Reservation expires**

Expected:
- Reservation becomes EXPIRED.
- Seat is released exactly once.

**Scenario 5: Duplicate reservation request**

Expected:
- Existing reservation is returned.
- No additional seat is consumed.

Use integration tests against PostgreSQL for concurrency-critical behavior. Do not rely exclusively on mocked repositories for these tests.

# 17. Acceptance Criteria

The initial implementation is considered complete when:

1. A teacher can create and publish a session.
2. Students can retrieve published sessions.
3. A student can book an available session.
4. Session Service owns and controls seat availability.
5. Booking Service owns booking records and statuses.
6. Temporary reservations have an expiry mechanism.
7. Concurrent booking requests cannot oversell seats.
8. Duplicate requests cannot create duplicate reservations.
9. Student booking limits are enforced under concurrency.
10. Partial failures between services are recoverable.
11. Booking history is retrievable.
12. APIs have validation and consistent error responses.
13. Automated unit and integration tests pass.
14. Each service owns its own database.
15. Future services can be introduced without violating current service boundaries.

---

# 18. Instructions for GitHub Copilot

Treat this PRD as the product and architectural specification.

**Before writing or modifying code:**

1. Inspect the complete existing repository structure.
2. Identify the existing implementations of User, Session and Booking services.
3. Review their dependencies, database schemas, APIs and configurations.
4. Identify incomplete features and architectural inconsistencies.
5. Provide an implementation plan mapped to the existing codebase.
6. Identify any conflicts between the existing implementation and this PRD.

**During implementation:**

- Do not blindly generate the entire application from scratch.
- Do not overwrite working implementations.
- Implement incrementally, service by service.
- Preserve existing project conventions where reasonable.
- Keep service ownership and database boundaries strict.
- Implement actual persistence and business logic, not placeholder responses.
- Write tests alongside implementation.
- Do not introduce unnecessary infrastructure or services.
- Do not implement future payment, notification, authentication or review workflows prematurely.
- Make API contracts explicit.
- Explain significant architectural decisions.
- Do not silently make assumptions where a business rule is unclear.

**Implementation order:**

1. Review existing code and report findings.
2. Complete User Service requirements.
3. Complete Session Service requirements.
4. Implement temporary reservation and concurrency protection.
5. Implement Booking Service.
6. Integrate Booking Service with Session Service.
7. Implement reliable booking workflow recovery.
8. Add automated tests, especially concurrency and failure tests.
9. Document APIs and local development instructions.

**Expected first response from Copilot:**

Do not start generating code immediately.

First provide:

- Existing repository structure analysis.
- Current implementation status of each service.
- Gaps against this PRD.
- Proposed development plan.
- Database and API changes required.
- Any architectural issues that need clarification.

Wait for approval before making substantial changes.
