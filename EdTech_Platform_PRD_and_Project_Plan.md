# EdTech Session Booking Platform — PRD & Project Plan

**Document status:** Draft for implementation planning  
**Audience:** Product owner, backend engineers, QA, and GitHub Copilot  
**Target implementation:** Java / Spring Boot microservices, using the versions and conventions already present in the repository  
**Primary domain:** Individual tutoring and school-managed classes

---

## 1. How to use this document

This PRD is based on the supplied product and architecture notes. Some details in those notes describe an example or a recommended design rather than a verified implementation. To prevent assumptions becoming accidental requirements, this document distinguishes:

- **Product requirements:** behavior the application should provide.
- **Proposed technical defaults:** the recommended starting design if the repository does not already establish a different choice.
- **Open decisions:** items that should be confirmed with the product owner before the related feature is enabled in production.

**Copilot must inspect the repository before editing it.** If the codebase already has a service boundary, framework version, authentication provider, database migration tool, or naming convention, preserve it unless there is a clear defect or an explicit instruction to change it. Do not create duplicate services or replace working infrastructure simply to match this document.

The notes refer to a planning context of roughly **50,000 registered accounts across approximately 150 schools**. Treat these numbers as provisional context, not verified production telemetry or a performance guarantee. Monthly active users, daily active users, booking rates, and peak concurrency must be measured or confirmed separately.

### MVP implementation decisions

For the initial build, the platform will be implemented as a microservice architecture with clear business boundaries: API Gateway, User Service, Session Service, Booking Service, and Notification Service. Institute Service and school onboarding are deferred until the individual teacher/student journey and its authentication gate are complete. Payment Service is later and only introduced when provider and policy decisions are confirmed.

The intended authentication approach is in-app registration/login and server-side authorization, with no external identity provider or SSO. To prioritize the standalone teacher/student workflow, implementing authentication is deferred until that workflow is complete. Until then, all services are local-development-only and must use test identities only; do not expose unauthenticated APIs to a network or production environment. Before public deployment, add secure password hashing, authenticated identity propagation, and server-side authorization that does not trust client-supplied roles.

The first product slice is the **individual learning journey**: a teacher creates a profile, publishes available sessions, and a student discovers and books an eligible session. Institute membership, school rosters, and bulk onboarding are intentionally out of this first slice.

## 2. Product summary

The platform connects students with educators through two supported experiences:

1. **Individual learning:** students and independent teachers use the platform directly. Independent teachers publish available sessions, and an individual student books a one-to-one or small-group session. A group session can accommodate no more than five students.
2. **Institute-managed learning:** a school or other educational institute onboards its educators and students. Educators schedule classes for students associated with that institute, and students attend according to their enrollment and the school's rules.

The most important backend correctness requirement is that a session must never be overbooked, even when several students request the last seat simultaneously. Repeated requests caused by double-clicks, network retries, or client timeouts must not create duplicate bookings.

### 2.1 Product goals

- Allow an individual student to discover and book eligible teacher sessions.
- Allow independent teachers to publish availability and manage their sessions.
- Allow institutes to onboard people in bulk and manage their own educators, rosters, and class schedules.
- Enforce session capacity and teacher scheduling rules at the database boundary, not only in application code.
- Make booking requests safe to retry.
- Send booking-related notifications without making the booking transaction depend on an email/SMS provider being available.
- Keep institute data isolated so users cannot view or change another institute's students, classes, or bookings.
- Provide automated tests that prove the key booking rules under concurrent load.

### 2.2 Success measures

Capture baseline telemetry first; do not invent production metrics. Track:

- Successful bookings and booking failures by reason.
- Capacity conflicts (`SESSION_FULL`) and duplicate/idempotent requests.
- Number of active users and booking requests over time.
- Booking request latency, database connection-pool saturation, and error rates.
- Number of teacher scheduling conflicts rejected.
- Institute import totals: created, skipped, and failed rows.
- Notification delivery failures and retry counts.
- Payment success/failure and time spent in pending-payment state, if payment is enabled.

## 3. Users, roles, and permissions

A user may have an individual account, an institute affiliation, or both if the product explicitly supports linking accounts. Do not assume an email domain alone grants institute access; institute membership must be verified from trusted enrollment or admin-managed membership data.

| Role | Main capabilities | Restrictions |
|---|---|---|
| Individual student | View available individual sessions, book/cancel/reschedule according to policy, view own bookings | Cannot manage teachers, other students, or institute rosters |
| Independent teacher | Manage own profile and availability; publish and manage own sessions; view own roster | Cannot modify another teacher's schedule |
| Institute student | View eligible institute classes and own schedule; view own history | Can access only the institute/classes for which they are enrolled and their own records |
| Institute educator | Create and manage classes permitted by the institute; view eligible rosters | Must belong to the institute and must not access other institutes' records |
| Institute administrator | Manage institute membership, roles, rosters, and imports | Restricted to the administrator's institute |
| Platform administrator / operations | Create/manage institutes and run authorized support/onboarding operations | Privileged actions must be audited and limited to authorized operators |

When the authentication phase is implemented, authentication and role enforcement will be app-managed rather than delegated to an external provider. Roles will be persisted as application data and enforced server-side through authorization checks and domain validation. Until then, local workflow testing must use test identities only and must not be treated as secured access control.

### 3.1 MVP service architecture and ownership

| Service | Primary responsibility | Key owner data |
|---|---|---|
| API Gateway | Public entrypoint, routing, validation, request propagation | External API surface |
| User Service | User profiles, credentials, role assignments, status | User identities and app-managed roles |
| Session Service | Independent-teacher session definitions, publication, time-zone validation, overlap protection | Scheduled sessions and declared capacity limit |
| Booking Service | Booking creation, seat allocation/capacity enforcement, cancellations, idempotency | Bookings and allocated seats |
| Notification Service | Booking/reminder/import notifications | Outbox-driven delivery |
| Institute Service (later phase) | Institute records, memberships, classes, rosters, import jobs | Institute membership and enrollment |
| Payment Service | Pay-in-flow only when approved | Payment state and compensation |

This split describes the target service boundaries, not a claim that every service already exists. The individual journey delivery sequence is User Service → Session Service → Booking Service (student discovery and seat allocation) → in-app authentication/authorization gate. Session Service owns scheduled session definitions and declared maximum capacity; Booking Service alone owns seat allocation and booking counts. Institute onboarding follows completion of both the individual teacher/student workflow and its authentication gate.

## 4. Core business rules

### 4.1 Sessions and capacity

- A one-to-one session has a maximum student capacity of **1**.
- A group session has a maximum student capacity of **5**. Do not allow the client to increase this limit beyond the configured product maximum.
- A session can accept bookings only while it is open, published, and eligible for booking under the applicable scheduling rules.
- A booking is not accepted if the session has no remaining capacity.
- Capacity must never become negative or exceed the maximum, even if an application bug or concurrent request occurs.
- A student must not hold more than one active booking for the same session.
- A teacher must not be scheduled for overlapping sessions. Use a database-supported time-range constraint when supported by the chosen database, rather than checking only exact matching start times.
- Store session times with unambiguous time-zone handling. Persist an instant and the relevant teacher/institute time-zone identifier where needed; handle daylight-saving transitions deliberately.

### 4.2 Individual booking

- The student signs in, searches or views available sessions, selects a session, and submits a booking request.
- The server validates the authenticated user, session eligibility, booking policy, and available capacity.
- The booking endpoint accepts an `Idempotency-Key` header for create-booking requests.
- The database is the final authority for seat allocation. A prior availability read or cache check is informational and is not sufficient to guarantee a seat.
- The response shows a clear outcome: booking accepted/confirmed, payment pending (if payment is enabled), session full, already booked, or another validation failure.
- Cancellation and rescheduling follow a configured policy. Do not hard-code an unapproved cancellation window or refund policy.

### 4.3 Institute-managed classes

- An institute educator creates or publishes a class associated with an institute and an eligible roster.
- Only users whose active membership/enrollment permits attendance may be assigned to the class.
- A school class is not charged to each student by default in the described flow; institute-level billing is a separate product decision.
- Institute students cannot book arbitrary individual sessions under school privileges unless the product explicitly allows it.
- Changes to a roster or a user's institute membership must not erase historical attendance or booking records.

### 4.4 User onboarding

**Individual onboarding**

- A person registers through the website/application.
- The identity/contact verification mechanism follows the current authentication provider (email/OTP is the proposed user experience in the notes).
- The person receives only the roles and capabilities permitted by the registration and verification flow. Users must not grant themselves educator, institute-admin, or platform-admin privileges.

**Institute onboarding**

- An authorized institute administrator or platform operations user submits a spreadsheet of institute members.
- Each row contains, at minimum, an email, an allowed role, and an institute identifier. Add other columns only after the product confirms them.
- Validate file type, size, headers, email syntax, allowed roles, institute access, duplicates within the file, and duplicates against existing records.
- Process rows independently so one invalid row does not prevent valid rows from being processed.
- The result includes a job ID and row-level outcomes: created/pre-provisioned, skipped, or failed with a safe, actionable reason.
- Reprocessing the same file must not create duplicate memberships/accounts. Use a unique key such as normalized email + institute ID for the institute membership/import operation.
- Do not silently merge an existing individual account into an institute account. Until the product chooses a linking policy, flag the row for review or reject it with a clear reason.
- Use asynchronous processing for large imports. Direct Google Sheets API access versus CSV/XLSX upload is an open implementation decision; the initial default is an uploaded CSV/XLSX import unless the repository already integrates with Google Sheets.

### 4.5 Payments (conditional feature)

The notes describe payments for individual sessions but do not confirm the provider, pricing, refunds, or whether payment is part of the current build. Therefore:

- Keep payment integration behind a clearly separated service/interface.
- Do not charge real money, store raw card details, or add a payment provider without explicit configuration and approval.
- If payment is in scope, a booking reserves capacity while in `PENDING_PAYMENT`; payment success transitions it to `CONFIRMED`, and failure/timeout transitions it to `CANCELLED` and releases capacity.
- Institute classes use a non-per-student payment path unless a school billing requirement is confirmed.
- A reservation expiry duration, refund policy, and late payment handling must be configured/approved rather than guessed.

## 5. Proposed service architecture

The following service split is a recommended starting point, not a claim that these services already exist. Map it to the current repository first.

| Component | Responsibility | Owns its data |
|---|---|---|
| API Gateway | Public routing, rate limiting, request correlation, edge-level token validation if applicable | Gateway configuration only |
| Identity / Authentication | Sign-in, token issuance/validation integration, trusted identity and role claims | Identity data, if not provided by an external IdP |
| User/Profile | User profile and contact details, where separate from identity | User/profile database |
| Institute / Enrollment | Institute records, memberships, roles scoped to an institute, class rosters, spreadsheet imports | Institute/enrollment database |
| Session Service | Independent-teacher session definitions, publication, time zones, teacher conflict rules | Session database |
| Booking | Bookable session inventory, capacity reservation, booking status, cancellations/rescheduling, idempotency records | Booking database; PostgreSQL is the proposed default |
| Payment (conditional) | Payment attempts, provider integration, payment state, refund integration | Payment database/provider references; never raw card data |
| Notification | Email/SMS/push delivery, templates, retries, delivery status | Notification database/queue state as needed |
| Message broker (proposed) | Asynchronous events between services (Kafka is the proposed default if already available) | Broker topics/retention configuration |

### 5.1 Service ownership and consistency

- Each service owns its database/schema and accesses its own data through its API or events. Do not let one service query another service's tables directly.
- The Booking service must have an authoritative local record of each bookable session's capacity and status, or an equivalent transactional ownership model. Do not implement a capacity check by reading another service's database and then writing a booking independently.
- Proposed flow: Session Service publishes/updates eligible sessions; Booking maintains the local bookable-session inventory needed to atomically reserve seats. Define how session edits/cancellations propagate and how conflicting updates are handled before implementing event contracts.
- Use synchronous HTTP for requests that require an immediate answer, and events for side effects and cross-service state propagation. Do not make Notification part of the synchronous booking success path.
- Redis may be introduced for cache/fast-fail use after measurement. It must not be the sole correctness mechanism for booking capacity or duplicate protection.

### 5.2 Proposed technology defaults

Use these only if compatible with the current repository:

- Java and Spring Boot, matching the project's current versions and Java toolchain.
- PostgreSQL for transactional booking and enrollment data.
- Flyway or Liquibase for versioned schema migrations, whichever is already used.
- Spring Security / OAuth2 Resource Server or the current identity integration for JWT validation.
- Kafka for asynchronous domain events if a broker is already part of the application or explicitly selected.
- Redis for optional availability caching/rate-limit support, not as the final booking authority.
- OpenAPI for API documentation if a standard already exists in the repository.

Do not add a new infrastructure dependency only to follow this suggested list. Prefer existing project conventions and explain any proposed dependency before introducing it.

## 6. Main end-to-end flows

### 6.1 Individual student books a session — no payment configured

1. Client sends an authenticated request through the gateway, including `Idempotency-Key`.
2. Booking service validates the user and the session's published/open status. It performs any necessary authorization checks with trusted membership/identity data.
3. In one local database transaction, the Booking service claims one seat, creates the booking, records the idempotency outcome, and inserts any required outbox event.
4. If the session is full, already booked by this student, closed, or otherwise invalid, the transaction is rolled back and a clear conflict/validation response is returned.
5. After commit, an outbox relay publishes the event (if messaging is configured); Notification sends the confirmation asynchronously.
6. The client receives a stable booking ID and current booking status.

### 6.2 Individual student books a paid session — only if payments are enabled

1. Booking reserves capacity, creates a `PENDING_PAYMENT` booking, records the idempotency request, and writes `PaymentRequested` to the outbox in one local transaction.
2. An outbox relay publishes `PaymentRequested`.
3. Payment performs the provider operation and emits `PaymentSucceeded` or `PaymentFailed` through its own reliable messaging path.
4. Booking handles the result idempotently. Success changes the booking to `CONFIRMED`; failure or approved timeout changes it to `CANCELLED` and releases the held seat exactly once.
5. Notifications are emitted after the relevant state transition. A notification failure must not reverse a successful booking/payment.
6. A scheduled recovery job detects stale pending bookings and applies the configured timeout/compensation policy.

This is a proposed choreography-based **Saga**. Implement it only when payment and event broker requirements are confirmed.

### 6.3 Institute educator schedules a class

1. Educator authenticates and the service verifies educator role plus institute membership.
2. Session Service validates the teacher's availability and overlapping-session rules.
3. The class is created/published with institute and schedule metadata.
4. The class/roster is made available to Booking through the agreed API/event integration; Booking creates or updates its local bookable-session record.
5. Only enrolled students can be assigned/attend. No per-student payment is initiated by default.
6. Confirmation/reminder notifications are sent asynchronously.

### 6.4 Institute member spreadsheet import

1. Authorized user uploads a supported file.
2. API returns an import job identifier.
3. Worker validates each row, normalizes keys, checks institute authorization, and applies idempotent account/membership creation.
4. Valid rows succeed independently; invalid rows are reported without exposing sensitive information.
5. Authorized user can poll or retrieve the completed job's summary and row-level report.
6. Audit log records who initiated the import and when. File retention and deletion behavior should follow a defined privacy policy.

## 7. Booking concurrency, idempotency, and database safety

This is the platform's highest-priority correctness area.

### 7.1 Proposed seat-allocation algorithm

**Default recommendation: one atomic conditional database update.** The source notes also mention optimistic locking with a `@Version` field. Those are alternative primary strategies; do not implement both as competing seat-allocation mechanisms without a specific reason. If the existing repository already has a tested optimistic-locking design, preserve and document it instead of rewriting it automatically.

With PostgreSQL, a capacity counter can be claimed atomically using the equivalent of:

```sql
UPDATE bookable_sessions
SET booked_count = booked_count + 1
WHERE id = :session_id
  AND status = 'OPEN'
  AND booked_count < max_capacity;
```

- One updated row means capacity was claimed.
- Zero updated rows means the session is unavailable/full (distinguish a missing session from a full one as needed).
- Perform the seat claim and booking insert/status update in the same local transaction.
- If any required write fails, roll back the complete transaction.
- For a cancellation or payment compensation, decrement the counter in a guarded transaction only if the booking actually transitions from an active seat-holding state to a state that no longer holds capacity. This must be safe to retry.

The application must not perform only a Java-level `if (bookedCount < maxCapacity)` check followed later by an unconditional increment. That read-then-write sequence is unsafe under concurrency.

### 7.2 Required database safeguards

Use PostgreSQL or equivalent relational constraints where possible:

- `CHECK (max_capacity > 0)` and `CHECK (booked_count >= 0 AND booked_count <= max_capacity)`.
- A unique active-booking constraint for `(session_id, student_id)`, allowing rebooking after cancellation only if product policy permits. In PostgreSQL this can be a partial unique index for active statuses.
- A unique idempotency record key scoped to the authenticated caller, such as `(user_id, idempotency_key)`.
- A request hash/fingerprint tied to the idempotency key. Reusing the same key with a different request body must be rejected.
- A scheduling constraint that prevents overlapping teacher time ranges when supported by the chosen persistence model. An exact `(teacher_id, start_time)` unique index alone does not prevent sessions with different start times that overlap.
- Foreign keys and indexes for the core lookup paths.

### 7.3 Idempotency behavior

- Client supplies an `Idempotency-Key` for every booking attempt and reuses the same key only when retrying that same logical request.
- Store the key, caller, request hash, lifecycle status, resulting booking ID/response, and timestamps durably in the Booking database.
- First request claims the key and performs the booking transaction.
- Repeated request with the same key and same payload returns the stored result once complete; if the first request is still in progress, return a documented pending/conflict response or wait briefly within a bounded timeout.
- Same key with a different payload returns a client error.
- A different key cannot bypass the unique active booking constraint for the same student/session.
- Retention/expiry must be explicitly configured. Do not rely only on Redis TTL for correctness; deletion of an idempotency record must not permit duplicate active bookings.

### 7.4 Transaction and outbox rules

When asynchronous events are used, the local transaction must persist the booking-state change and its outbox event together. A relay publishes committed outbox rows to the broker. Delivery is generally **at least once**, so consumers must be idempotent; do not claim exactly-once end-to-end behavior.

Use an outbox table with at least an event ID, aggregate/booking ID, event type, payload/schema version, status or publication metadata, created timestamp, and retry/error metadata as appropriate. Add monitoring for stuck or repeatedly failing rows.

### 7.5 Saga and Outbox are different

- **Saga:** defines how a multi-service business process progresses and compensates for failure, such as holding a seat, attempting payment, and releasing the seat when payment fails.
- **Outbox:** reliably records messages in the same local transaction as the state change so the message is not lost between a database commit and broker publication.

The Outbox helps deliver Saga messages; it does not itself implement the Saga.

## 8. Suggested data model (logical, not final migrations)

Exact fields and ownership must follow existing entities and migration conventions. Avoid duplicate authoritative copies of the same data across services.

### Booking service

**`bookable_sessions`**

- `id`
- `teacher_id` (external identity/reference; not a cross-service foreign key)
- `institute_id` (nullable for individual sessions, if applicable)
- `session_type` (`ONE_TO_ONE` or `GROUP`)
- `max_capacity` (1 for one-to-one, at most 5 for group)
- `booked_count`
- `start_time`, `end_time`, time-zone metadata as required
- `status` (for example, `OPEN`, `CLOSED`, `CANCELLED`)
- schedule version/source event metadata for idempotent session updates
- audit timestamps

**`bookings`**

- `id`
- `session_id`
- `student_id`
- `status` (minimum: `CONFIRMED`, `CANCELLED`; add `PENDING_PAYMENT` only if payment is enabled)
- created/updated timestamps
- cancellation/reschedule reason and related audit data as required
- optional provider/payment reference, never raw payment credentials

**`idempotency_records`**

- caller/user ID and idempotency key (unique together)
- request hash
- processing/result status
- booking ID and/or saved response representation
- created/updated/expiry timestamps

**`outbox_events`** (if broker events are enabled)

- event ID
- aggregate/booking ID
- event type and schema version
- JSON payload
- status, attempts, last error, created/published timestamps

**Optional `processed_events`**

- consumer name and event ID, unique together, to avoid applying the same message twice.

### Institute / Enrollment service

- `institutes`
- `memberships` (user ID, institute ID, role, status; unique normalized user/institute membership as policy dictates)
- `class_rosters` or enrollment relationship, depending on whether classes are owned by Session Service or Institute Service
- `import_jobs` and `import_job_rows` with safe row-level results

### Session Service

- educator availability rules and exceptions
- scheduled session definitions/publication state
- teacher time-zone and recurrence metadata
- an overlap prevention strategy for scheduled ranges

### Data ownership guardrail

The logical model above is a guide, not permission for Copilot to create all tables in one shared database. Each service owns its persistence. The Booking service needs enough local inventory data to enforce capacity transactionally.

## 9. Proposed API surface

Adapt endpoints and response structures to the existing API conventions. Version public APIs and document the error contract.

| Method | Endpoint | Purpose |
|---|---|---|
| `GET` | `/api/v1/sessions` | Search/list published sessions visible to the caller |
| `GET` | `/api/v1/sessions/{sessionId}` | Retrieve session details and current availability |
| `POST` | `/api/v1/bookings` | Create a booking; requires `Idempotency-Key` |
| `GET` | `/api/v1/bookings/{bookingId}` | Read a booking permitted to the caller |
| `GET` | `/api/v1/me/bookings` | List the authenticated user's bookings |
| `POST` | `/api/v1/bookings/{bookingId}/cancel` | Cancel if policy permits; idempotent state transition recommended |
| `POST` | `/api/v1/bookings/{bookingId}/reschedule` | Reschedule if policy permits, without temporarily double-claiming capacity |
| `POST` | `/api/v1/institutes/{instituteId}/imports` | Start an authorized member import job |
| `GET` | `/api/v1/imports/{jobId}` | Get import status and summary |
| `GET` | `/api/v1/imports/{jobId}/rows` | Get authorized row-level import results |
| `POST` | `/api/v1/institutes/{instituteId}/classes` | Create/publish an institute class, based on service ownership |

A suggested booking request includes `sessionId` and any required policy fields. The authenticated identity must determine the student ID; do not trust a client-provided `studentId` without verifying it against the caller's permissions.

Suggested error cases include: `400` malformed request, `401` unauthenticated, `403` forbidden, `404` not found or deliberately concealed, `409` session full/already booked/conflicting state/idempotency in progress, `422` domain validation failure, `429` rate limited, and `5xx` unexpected server errors. Use the repository's existing error envelope if one exists.

## 10. Events (if a broker is selected)

Use versioned event schemas, stable event IDs, correlation IDs, timestamps, and aggregate IDs. Suggested events:

- `SessionPublished`
- `SessionUpdated`
- `SessionCancelled`
- `BookingCreated` or `BookingConfirmed` for non-payment bookings
- `PaymentRequested` (only if payments are enabled)
- `PaymentSucceeded` / `PaymentFailed` (only if payments are enabled)
- `BookingCancelled`
- `ImportCompleted`
- `NotificationRequested` (or notification-specific domain event consumption)

Specify which service emits and consumes each event, the source of truth, retry policy, dead-letter handling, schema compatibility, and how duplicate events are identified. Consumers must be idempotent. Do not publish a success event before its corresponding local transaction commits.

## 11. Non-functional requirements

### Reliability and correctness

- No overbooking under concurrent requests.
- No duplicate active booking for the same student/session.
- Booking-state changes and required outbox records commit or roll back together.
- Retried cancellation/compensation does not decrement capacity twice.
- A broker or notification provider outage does not corrupt a committed booking.
- Import jobs support partial failures and safe retry.

### Security and privacy

- Validate authentication and authorization on every protected service endpoint; a gateway check alone must not allow direct access to a downstream service.
- Enforce institute/tenant scoping server-side for every read and write.
- Do not trust role, student ID, institute ID, price, capacity, or booking status supplied by an untrusted client.
- Keep secrets and provider credentials out of source control and logs.
- Avoid logging access tokens, OTPs, payment data, or unnecessary student personal information.
- Audit privileged operations such as imports, membership changes, schedule cancellation, and administrative overrides.
- Apply rate limits to login, import, and booking endpoints as appropriate.

### Performance and scale

- Start with the planning context of approximately 50K registered users only as a sizing reference; confirm active users, booking throughput, and peak concurrency before setting hard SLOs.
- Run load tests using both realistic mixed traffic and a hotspot test where many callers try to claim the same final seat.
- Measure database connection pools, query/index performance, API latency, queue lag, and event retry rates.
- Cache read-heavy availability only after measuring; cached availability can be stale and must never grant a seat by itself.
- Add read replicas, pooling, queueing, partitioning, or sharding only when metrics identify a bottleneck. Do not prematurely introduce distributed locks or sharding.

### Observability and operations

- Structured logs with request/correlation ID and safe actor/resource identifiers.
- Metrics for booking outcomes, capacity conflicts, duplicate requests, latency, transaction failures, pending-payment age (if applicable), outbox backlog, consumer lag, import outcomes, and notification failures.
- Health/readiness checks for service and dependencies.
- Trace request paths across synchronous calls and asynchronous messages if tracing infrastructure exists.
- Document database migration and rollback/recovery procedures. Avoid destructive migrations without a data migration plan.

## 12. Testing and acceptance criteria

### Unit tests

- Role/authorization rules and institute scoping.
- Session capacity rules and booking status transitions.
- Idempotency key validation and request-hash mismatch behavior.
- Cancellation and compensation guards.
- Import row validation and normalization.

### Integration tests

- Database constraints are active in the test database, not mocked away.
- Successful booking increments/reserves capacity and persists exactly one booking.
- Full/closed/missing sessions return the documented result.
- Duplicate booking for the same student/session is rejected or returns the original result as appropriate.
- The same idempotency key + same payload returns the same logical booking result.
- The same key + different payload is rejected.
- Outbox row and booking/session changes commit together.
- Consumers can process duplicate messages without changing state twice.
- Institute users cannot read/write another institute's data.
- A bad row in an import does not roll back valid rows.

### Mandatory concurrency tests

Run these as repeatable integration tests against PostgreSQL or a database with equivalent locking/constraint semantics:

1. **Last-seat race:** create a group session with capacity 5 and 0 bookings; submit substantially more than five parallel booking requests from distinct eligible students. Exactly five may acquire seats; final capacity must equal 5 and no invariant may be violated.
2. **Last-seat race from 4/5:** two or more distinct students concurrently try the single remaining seat. Exactly one succeeds.
3. **Same idempotency key:** many parallel identical requests for one user/key produce one logical booking and a consistent replayed response.
4. **Same student, different keys:** parallel attempts by one student for one session produce at most one active booking.
5. **Cancellation retry:** replay cancellation/compensation does not free more than one seat.
6. **Payment failure/timeout:** only when payment is in scope, a failed or expired pending booking releases its seat once; late or duplicate payment events do not incorrectly confirm a cancelled booking.
7. **Teacher overlap:** parallel schedule creation attempts for overlapping periods cannot both succeed.

For every concurrency test, assert persisted database state, not just HTTP responses.

### End-to-end acceptance scenarios

- An individual student can sign in, find an eligible session, book it, and view the result.
- Two students cannot overbook the final seat.
- A student retrying after a timeout does not create a duplicate booking.
- An independent teacher can publish sessions and cannot edit another teacher's sessions.
- An institute administrator can import members and review row-level results.
- An institute educator can create a class for their institute's roster, and a student outside that roster cannot access it.
- Notification failure does not turn a successful booking into a failed booking.
- If payments are enabled, a payment failure or timeout safely cancels the pending booking and releases capacity.

## 13. Phased implementation plan

Do work in small reviewable phases. Each phase should end with passing tests and a short summary of changed files, migrations, APIs, and any open issues.

### Phase 0 — Repository discovery and technical design

**Tasks**
- Inspect repository layout, service boundaries, dependency versions, database setup, security configuration, migrations, tests, CI, local run instructions, and existing patterns.
- Map current components against this PRD; list what exists, what is incomplete, and what is missing.
- Verify the current database, broker, auth provider, and payment integration rather than assuming them.
- Produce a short implementation plan and identify conflicts with this PRD before broad edits.

**Exit criteria**
- A repository inventory is documented.
- Proposed changes reuse established project conventions.
- Payment/provider/broker decisions are called out clearly and no real payment integration is enabled by assumption.

### Phase 1 — User Service domain foundation for individual accounts

**Tasks**
- Define the individual student and teacher profile model and the app-managed role model.
- Implement the User Service domain foundation, including test/local profile creation, profile retrieval/update, unique normalized email, and role/status data.
- Do not use real credentials or real-user data while authentication is deferred.
- Add request validation, consistent error responses, and tests for profile creation, duplicate email, and role/status data.

**Exit criteria**
- Development/test student and teacher profiles can be created and managed for the local workflow.
- The service is explicitly treated as a local prototype, not an internet-facing user registration system.

### Phase 2 — Session Service: independent-teacher session definitions

**Tasks**
- Implement independent-teacher session creation, retrieval, update, publication, and cancellation.
- Validate time-zone-aware input, capacity limits, and teacher ownership; prevent overlapping published sessions.
- Define the Session-to-Booking inventory contract without sharing database tables. Session Service declares capacity; Booking Service later owns seat allocation/counting.
- Add tests for ownership, invalid time ranges, and overlapping sessions.

**Exit criteria**
- An independent teacher can publish sessions and cannot manage another teacher's schedule.
- Overlapping sessions cannot both be published.

### Phase 3 — Booking Service: individual student discovery and booking

**Tasks**
- Implement discovery/listing of eligible published individual sessions.
- Implement booking creation, booking history, and safe cancellation/rescheduling.
- Enforce atomic capacity allocation, active-booking uniqueness, and idempotency in Booking.
- Add PostgreSQL-backed concurrency tests for capacity and retry behavior.

**Exit criteria**
- A student can discover and book an eligible individual teacher session.
- Concurrent booking requests cannot exceed capacity or duplicate an active booking.

### Phase 4 — In-app authentication and authorization gate (after the standalone workflow)

**Tasks**
- Implement in-app registration/login and secure password hashing; do not add an external identity provider.
- Derive the caller identity from the authenticated session/token rather than request-supplied user IDs.
- Restrict privileged role assignment and enforce authorization in every downstream service.
- Add authentication, role-escalation, and ownership tests.

**Exit criteria**
- Unauthenticated callers cannot use protected user, scheduling, or booking operations.
- A client cannot choose its own privileged role or act as another user.
- The application is not exposed publicly until this gate passes.

### Phase 5 — Notifications

**Tasks**
- Confirm whether a broker is required and select one before implementing provider-specific wiring.
- Persist notification events reliably via an outbox if asynchronous delivery is enabled.
- Add idempotent consumers, delivery retries, and observable failures.

**Exit criteria**
- Notification-provider failures do not roll back successful bookings.
- Duplicate event delivery does not duplicate notification effects.

### Phase 6 — Institute and school onboarding (deferred until individual flow and auth gate are complete)

**Tasks**
- Implement institute and membership CRUD, school rosters, and server-side institute boundaries.
- Confirm the spreadsheet intake method and implement import job lifecycle, row validation, idempotency, and row-level results.
- Define existing-account conflict and account-linking policy before enabling automatic linking.
- Add tests proving cross-institute access is denied.

**Exit criteria**
- Institute data is isolated and roster imports can be safely retried.
- Existing individual accounts are not linked to school records without a defined rule.

### Phase 7 — Optional payment integration

**Tasks**
- Confirm provider, pricing, refund/cancellation policy, and pending-booking timeout.
- Only after confirmation, implement payment state, compensation, outbox events, and idempotent event handling.

**Exit criteria**
- Payment can be enabled through explicit configuration and failure compensation is retry-safe.

### Phase 8 — Hardening, load tests, and release readiness

**Tasks**
- Add metrics, dashboards/alerts, structured logs, health checks, and operational documentation.
- Run mixed-workload load tests and same-session hotspot tests; record actual throughput and bottlenecks.
- Review database indexes, connection pools, rate limits, secrets, authorization, and privacy of logs.
- Document setup, migrations, local development, testing, deployment variables, and recovery procedures.

**Exit criteria**
- CI passes; key APIs and migrations are documented; security review has no unresolved critical findings.
- Load-test results and agreed SLOs are recorded rather than guessed.

## 14. Open product/technical decisions

These decisions are not fully established by the source notes. Use safe defaults and keep feature flags/configuration where appropriate, but do not silently invent production business policy.

| Decision | Default for initial implementation | Confirm before production |
|---|---|---|
| Payment required for individual sessions? | Do not charge real money; keep payment integration behind an interface until approved | Provider, price, currencies, refunds, payment timeout, school billing |
| Message broker | Reuse existing broker; otherwise defer events or propose Kafka for review | Kafka/RabbitMQ/other, hosting, topics, schema evolution |
| Seat-allocation approach | Atomic conditional DB update | Preserve existing tested `@Version` optimistic-locking design if that is already implemented |
| Institute import source | CSV/XLSX upload with async processing | Direct Google Sheets API, permitted file formats/size, retention policy |
| Existing individual account joins institute | Flag/reject for manual review | Account-linking and consent rules |
| Cancellation/reschedule policy | Store policy/config; don't hard-code an invented window | Cutoff, penalties, refunds, teacher/admin overrides |
| Group capacity | Maximum 5 students | Whether lower capacities can be configured per session |
| Booking hold timeout | Configured only if payment is enabled | Approved duration and late payment behavior |
| Scale/SLO targets | Measure baseline first | Expected peak concurrency, booking RPS, latency/error objectives |
| User metrics | Clearly label registered users separately from DAU/MAU | Actual analytics definitions and data source |

## 15. Out of scope for the initial MVP unless already required

- Replacing the current identity provider or introducing a new authentication platform.
- Building a full school billing/contract/invoicing system.
- Real payment processing before provider, pricing, and refund policies are confirmed.
- Multi-region active-active deployment, database sharding, or distributed locks before metrics justify them.
- AI-based teacher matching, advanced recommendation engines, marketplace reviews, video conferencing, or content/course management not described in the source notes.
- Treating Redis cache contents as authoritative booking state.

## 16. Definition of done

A feature is done only when:

- API and domain behavior match this PRD and current product decisions.
- Authorization and institute scoping are enforced server-side.
- Database migrations are versioned and safe for existing data.
- Unit and integration tests cover success, failure, and retry behavior.
- Booking-related concurrency requirements are tested against a real database.
- Logs/metrics are sufficient to diagnose failures without leaking sensitive data.
- API/event contracts and any new configuration are documented.
- CI passes and no unrelated code has been changed unnecessarily.
- Copilot reports any unresolved decision or incomplete test honestly instead of claiming completion.

---

# Appendix A — Compact business flow

```text
Individual student
  -> API Gateway / authentication
  -> Booking: validate + claim capacity + persist booking/idempotency/outbox atomically
  -> (if enabled) Payment Saga: PENDING_PAYMENT -> CONFIRMED or CANCELLED + seat release
  -> Outbox relay / message broker
  -> Notification: confirmation, cancellation, and reminders

Institute administrator / operations
  -> Upload roster spreadsheet
  -> Import job: validate each row + idempotent account/membership creation
  -> Row-level results + audit log

Institute educator
  -> Session Service: validate institute membership + teacher availability + no overlap
  -> Publish class/session
  -> Booking inventory is created/updated through an agreed API/event integration
  -> Eligible roster students view/attend the class
```

# Appendix B — Important implementation guardrails

1. Do not use a cached availability response as proof that a seat is available.
2. Do not use a Java-only capacity check followed by an unconditional write.
3. Do not rely only on a Redis lock or Redis TTL to prevent duplicate bookings.
4. Do not share database tables directly between microservices.
5. Do not publish Kafka events before the local transaction commits; use an outbox when reliable events are required.
6. Do not assume events arrive exactly once; make consumers idempotent.
7. Do not automatically enable payment processing without an explicitly configured provider and approved business policies.
8. Do not merge an existing individual account into an institute account without an explicit rule.
9. Do not trust `studentId`, `instituteId`, role, price, or session capacity from an untrusted request body.
10. Do not claim test or load-test success unless the commands were run and the results were observed.
