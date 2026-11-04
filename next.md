I’ll map the repository’s existing services and tests against the PRD phases, then check the key implementation details that determine what is genuinely complete versus only scaffolded. I’ll keep this read-only and call out any conclusions the repository can’t yet verify.

Read memory

Read 

Searched for regex `@(RestController|Controller)|@SpringBootApplication|@Entity|@Version|Idempotency|bookedCount|capacity|booking|session` (`**/services/{user-service,session-service}/src/**/*.java`), 235 results

Searched for regex `@Test|@SpringBootTest|@DataJpaTest|Testcontainers|MockMvc|booking|session|profile|role` (`**/services/{user-service,session-service}/src/test/**/*.java`), 90 results

Searched for files matching `**/{pom.xml,application*.yml,*Test.java,README.md,*Controller.java,*Service.java,*Repository.java,*Entity.java,*Exception*.java}`, 20 matches

The repo currently has two implemented services, User and Session, with integration tests; there is no Booking Service visible in the initial inventory. I’m checking the domain and persistence paths now, especially whether profile creation is still a local prototype and whether session overlap/capacity rules have meaningful enforcement rather than just API scaffolding.

Read 

Read 

Read 

Read 

Read 

Read 

Searched for regex `security|SecurityFilterChain|PasswordEncoder|BCrypt|Gateway|booking-service|notification-service|Institute|Flyway|Liquibase|PostgreSQL|Kafka|Testcontainers|outbox|Idempotency` (`**/*.{java,yml,yaml,xml,md,properties}`), 315 results

Read 

Read 

Read 

Read 

Read 

Read 

A key distinction is emerging: the core Session Service behavior is quite developed, including timezone validation and a race test for overlapping publications, but it trusts a test-identity header and therefore is explicitly not production authorization. User Service hashes passwords, yet its public registration/update endpoints currently allow role assignment and account listing, so the PRD’s security/authentication gate remains a blocker before any network exposure. I’m checking the exact API and test environment to give you a practical next-step order.

Searched for regex `@RequestHeader|X-Test-Teacher-Id|@RequestParam|@PostMapping|@PutMapping|@GetMapping|@DeleteMapping` (`**/services/session-service/src/main/java/**/*.java`), 15 results

Read 

Read 

Read 

Read 

Read 

Read 

Read 

## Current State

The repo has two services: User Service and Session Service. The Booking Service, which is the next major component in the PRD’s individual learning journey, is not present.

PRD phase	            Status	                        What I found
Phase 0: 
Repository discovery	Partial	         Two separate Spring Boot services are present, both using Java                                    21 and Spring Boot 3.3.5. I found no gateway, notification                            service, migration tool, or CI configuration in the inspected repository.


Phase 1: 
User Service foundation	Mostly implemented	   User create/read/update, role/status fields,                                        duplicate-email handling, and BCrypt password hashing                                        are present. Email is trimmed but not normalized to                                             lowercase, so the PRD’s normalized-email uniqueness                                     requirement is not met. See UserService.java and User.java.


Phase 2: Session Service Mostly implemented	       Session create/read/update/publish/unpublish/cancel,                                            capacity and time-zone validation, and                                                teacher-overlap prevention are present. The overlap                                            tests include concurrent publication attempts. See                                                SessionService.java and                                                SessionControllerContractTest.java.


Phase 3: Booking Service	Not started	No booking service, booking records, seat allocation, idempotency, cancellation, or booking concurrency tests are present.


Phase 4: Authentication and authorization	Not started; required before exposure	There is no authentication/authorization layer. User registration accepts a client-supplied role, and update can change role/status; the tests even exercise promotion to PLATFORM_ADMIN. Session ownership comes from a caller-supplied X-Test-Teacher-Id header. These are local prototype mechanisms, not trusted identity. See UserController.java and SessionController.java.



Phases 5–8	Not started / later	Notifications, institute onboarding/imports, optional payments, and release hardening are not implemented. Payments remain conditional per the PRD. |

## Important Gaps

- Both services use Hibernate `ddl-auto: update` rather than versioned migrations. The PRD calls for versioned, safe migrations. See User Service configuration and Session Service configuration.
- Session tests use H2 in PostgreSQL compatibility mode. That is useful for contract testing, but it does not satisfy the PRD’s requirement to verify booking and concurrency correctness against PostgreSQL.
- The services bind to `127.0.0.1`, which aligns with the local-only prototype restriction. Keep them off public or shared network interfaces until authentication and authorization are implemented.
- The existing Surefire reports record 3 User Service tests and 5 Session Service tests passing. Those are existing build artifacts; I did not rerun tests, so they are not confirmation of the current source state.

## Recommended Next Steps

1. **Finish the Phase 1/2 foundations:** normalize emails consistently and enforce uniqueness on the normalized value; add versioned migrations; test the Session Service’s concurrent overlap behavior against PostgreSQL.
2. **Implement Phase 3 Booking Service:** define the Session-to-Booking inventory contract, then add atomic seat allocation, active-booking uniqueness, idempotency records, booking history, and safe cancellation. Add the required PostgreSQL-backed last-seat and retry concurrency tests.
3. **Implement Phase 4 authentication/authorization before network exposure:** replace test identity headers with trusted authenticated identity, prevent self-assigned privileged roles, and enforce ownership/authorization in each service.
4. **Then follow the deferred phases:** notifications; institute membership and imports after the individual workflow and auth gate; payments only after provider and policy decisions; finally observability, load testing, and release readiness.

This is a read-only repository review; no files were changed and no tests were run.



what does it mean

normalize emails consistently and enforce uniqueness on the normalized value; add versioned migrations; test the Session Service’s concurrent overlap behavior against PostgreSQL.
It means there are three pieces of technical housekeeping to do before building further:

1. **Normalize emails consistently.** Treat equivalent email inputs the same way, for example by trimming whitespace and converting to lowercase before saving and looking up an account. Then enforce uniqueness on that normalized value, so `Teacher@example.com` and ` teacher@example.com ` cannot become separate accounts. Currently, the service trims email addresses, but does not lowercase them, and the database uniqueness constraint applies to the stored email. See `UserService.java` and `User.java`.

2. **Add versioned migrations.** Instead of relying on Hibernate’s `ddl-auto: update` to adjust the database schema automatically, use numbered migration scripts, such as `V1__create_users.sql` and `V2__create_sessions.sql`. The scripts give each schema change a recorded version, making database setup and upgrades repeatable across development, tests, and deployments. The services currently use `ddl-auto: update` in their User Service configuration and Session Service configuration.

3. **Run the concurrent overlap test against PostgreSQL.** The Session Service already has a test that tries to publish two overlapping sessions for the same teacher at the same time and checks that only one succeeds. But the test profile uses H2, not PostgreSQL. Since database locking and concurrency behavior can differ, the test should also run against PostgreSQL and verify the persisted result: only one overlapping session is published. See `SessionControllerContractTest.java`.

In short: make email matching reliable, make schema changes controlled and repeatable, and verify the scheduling race using the database you intend to run in production.




One integration point needs a deliberate choice before booking can work end to end: how published session changes reach Booking Service. The PRD requires Booking to keep its own inventory for atomic seat allocation and forbids sharing Session Service’s database. It also says to define how publication, edits, and cancellations propagate. There’s no broker in the repo, so I’d first establish a service-to-service inventory contract, then build the booking API, idempotency and capacity protections, cancellation, and PostgreSQL-backed concurrency tests around it.

what does this line mean ?
There’s no broker in the repo, so I’d first establish a service-to-service inventory contract ?


**Separate Session and Booking services can be a good design**, and it matches the PRD’s ownership boundaries:

- **Session Service** owns the teacher’s schedule and whether a session is published, changed, or cancelled.
- **Booking Service** owns reservations, booking status, and the authoritative seat count.

The main challenge is keeping those services’ views of a session in sync. For this MVP, I’d keep them separate as the PRD intends, with separate databases, but make that synchronization an explicit, reliable contract. A single modular service could be simpler to operate, but would be a bigger departure from the existing service layout and the PRD’s architecture.

**What “service-to-service inventory contract” means**

Booking needs its own local record of each session it can accept bookings for: session ID, teacher, start/end time, maximum capacity, and whether it is open. Session Service must tell Booking when that information changes. Booking then uses its own database to claim seats atomically; it must not read Session Service’s database or rely on a separate availability check to guarantee a seat.

The “contract” specifies things like:

- How Session Service tells Booking to publish, update, or cancel a session.
- Which fields are sent, and how Booking identifies newer updates.
- How duplicate requests, failures, retries, and stale updates are handled.
- What happens if a session’s capacity is reduced below its current bookings.

A message broker such as Kafka or RabbitMQ is one way to deliver updates, but none is set up in this repo. A reasonable initial option is an internal HTTP endpoint in Booking for session inventory updates, with idempotent updates and retry handling. For stronger reliability, Session Service can record updates durably and retry delivery if Booking is unavailable. The important part is that a session update cannot silently disappear and leave Booking accepting seats for a cancelled or outdated session.


--------------------------------------------------------------------

Yes. If I set the PRD aside, I would **not start by splitting Session and Booking into separate deployable services**. Scheduling and seat allocation are tightly connected: a booking must use the current session status and capacity, and it must claim a seat atomically. Splitting them adds synchronization and failure cases before we know we need independent scaling.

**A practical design that can grow**

Start with one Spring Boot application organized into clear modules: `users`, `sessions`, `bookings`, and later `notifications`. Keep ownership boundaries in the code, but let Session and Booking use the same PostgreSQL transaction boundary. A booking can then validate the session, claim a seat, and persist the booking together without a broker or cross-service consistency problem.

For booking correctness, use PostgreSQL as the authority: atomically claim capacity, put a unique constraint on an active student/session booking, and persist idempotency outcomes with the booking. Keep the transaction short. Run multiple stateless application instances as traffic grows; use indexes and connection pooling, and add read caching only for non-authoritative availability displays. A cached “seat available” result must never grant the seat.

**When to split services**

Split Session and Booking later if measured load, separate team ownership, or deployment needs justify it. At that point, give Booking its own database and inventory, and propagate session changes through a transactional outbox and a broker. That can scale independently, but it introduces eventual consistency: for example, a cancellation event can be delayed while Booking still has an older view. The design must explicitly handle that window and define which operations fail closed.

One important scale detail: 50,000 registered accounts alone doesn’t determine the architecture. A single highly popular session can create contention on its capacity record even in a large system; adding more service instances doesn’t remove that serialization requirement. Measure booking traffic and concurrent attempts per session before adding infrastructure.

So my default recommendation is **modular monolith first, with strict module boundaries and PostgreSQL-backed booking correctness; split services when actual operating needs call for it**. If independent microservices are a firm requirement from the start, keep the separate services, but plan for reliable event delivery and stale-inventory handling as core requirements, not later polish.