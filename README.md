# EventSphere — Event Booking & Ticketing REST API

EventSphere is a backend-only, production-style **event booking and ticketing platform** built with
**Java 21 and Spring Boot 3.4**. Organizers publish events with priced ticket categories, customers
reserve and pay for tickets through a simulated payment gateway, receive signed QR-code tickets, and
door staff verify and check tickets in. Cancellations, refunds, notifications, reporting and a full
audit trail are included.

The project focuses on the parts of backend engineering that go beyond CRUD: **transactional
consistency, concurrency control (no overselling), idempotent payments, JWT security with refresh-token
rotation, role- and ownership-based authorization, caching, background jobs and automated testing.**

> Portfolio project — Backend Project 02 (global portfolio ID 06). All data is fictitious and no real
> payment provider is used.

---

## Contents

1. [Objectives](#objectives)
2. [Main features](#main-features)
3. [Technology stack](#technology-stack)
4. [Architecture overview](#architecture-overview)
5. [Folder structure](#folder-structure)
6. [Prerequisites](#prerequisites)
7. [Installation and configuration](#installation-and-configuration)
8. [Running with Docker](#running-with-docker)
9. [Running locally without Docker](#running-locally-without-docker)
10. [Database and migrations](#database-and-migrations)
11. [Running the tests](#running-the-tests)
12. [API documentation (Swagger UI)](#api-documentation-swagger-ui)
13. [Demo accounts](#demo-accounts)
14. [API examples](#api-examples)
15. [Booking workflow](#booking-workflow)
16. [Simulated payment workflow](#simulated-payment-workflow)
17. [Ticket verification workflow](#ticket-verification-workflow)
18. [Known limitations](#known-limitations)

More detail: [`docs/architecture.md`](docs/architecture.md) ·
[`docs/database-design.md`](docs/database-design.md) ·
[`docs/api-documentation.md`](docs/api-documentation.md) ·
[`docs/setup-guide.md`](docs/setup-guide.md)

---

## Objectives

- Model a realistic ticketing domain with clear business rules and state machines.
- Guarantee that tickets are **never oversold**, even under heavy concurrent demand.
- Keep booking, payment, ticket and refund records **consistent** under failure (single transactions,
  explicit lock ordering, database constraints as a last line of defence).
- Make payments **idempotent** so retries and double-clicks cannot double-charge or double-issue tickets.
- Enforce security at the API level: authentication, roles, and per-organizer ownership.
- Ship with migrations, seed data, Docker, CI and documentation a new developer can follow.

## Main features

| Area | Highlights |
|---|---|
| Authentication | Registration, login, BCrypt hashing, short-lived JWT access tokens, opaque **rotating refresh tokens** with reuse detection, logout/revocation, change password (signs out all sessions), `/auth/me` |
| Users & roles | `ADMIN`, `ORGANIZER`, `CUSTOMER`; admin user search, suspend/activate, role assignment; suspended users lose access immediately |
| Organizers | Customers apply → admin approves/rejects (grants `ORGANIZER` role) → admin can suspend/re-activate |
| Venues | CRUD, capacity, address, facilities, soft deactivation |
| Events | CRUD, draft/publish/unpublish/cancel, categories (concerts, conferences, technology, sports, workshops, festivals, business, education), date & booking-window validation, venue-capacity checks |
| Discovery | Public search by title, category, city, date range, price range, organizer; sort by date/price/title; pagination |
| Ticket categories | Multiple per event, decimal prices, total/remaining quantity, per-customer limit, sales window, activation; quantity changes preserve sold seats |
| Bookings | Multi-category reservations, per-customer limits, **atomic inventory reservation**, 15-minute reservation TTL, cancellation, automatic expiry job |
| Payments | Simulated gateway behind an interface, `Idempotency-Key`, one open payment per booking, success/failure simulation, retry after failure |
| Tickets | One ticket per seat, HMAC-signed verification token, **QR code PNG**, verification API, atomic check-in (duplicate check-ins rejected) |
| Refunds | Request → approve/reject → process; tickets invalidated, seats returned; event cancellation refunds everyone automatically |
| Notifications | Database-backed, created asynchronously after commit, delivered by a dispatcher job through an e-mail abstraction (dev implementation logs) |
| Reports | Organizer, per-event and admin reports computed with SQL aggregation (sales, revenue, attendance, refunds, popular events, monthly bookings) |
| Audit | Actor, action, entity, timestamp and JSON metadata for security-relevant and business actions; admin search API |
| Operations | Actuator health (DB + Redis), liveness/readiness probes, request-id logging, structured JSON logs in production |

## Technology stack

| Concern | Choice |
|---|---|
| Language / runtime | Java 21 (virtual threads enabled) |
| Framework | Spring Boot 3.4.1 (Web MVC, Validation, Security, Data JPA, Cache, Actuator) |
| Database | PostgreSQL 16, Flyway 10 migrations, Hibernate 6 (`ddl-auto=validate`) |
| Security | Spring Security 6, JJWT 0.12 (HS256), BCrypt |
| Caching | Redis 7 via Spring Cache (typed JSON serializers) |
| API docs | springdoc-openapi 2.7 / Swagger UI |
| QR codes | ZXing 3.5 |
| Testing | JUnit 5, Mockito, Spring Boot Test, MockMvc, Testcontainers (PostgreSQL) |
| Build / delivery | Maven, Docker (multi-stage), Docker Compose, GitHub Actions |

## Architecture overview

```mermaid
flowchart LR
    Client["API client / Swagger UI"] -->|HTTPS + JWT| Filters
    subgraph App[Spring Boot application]
        Filters["Request-id logging<br/>JWT authentication filter"] --> Controllers
        Controllers["REST controllers<br/>DTO validation"] --> Services
        Services["Domain services<br/>transactions · locking · rules"] --> Repos[Spring Data JPA repositories]
        Services --> Gateway["PaymentGateway<br/>simulated adapter"]
        Services -->|after-commit events| Notify[Notification listener]
        Jobs["Scheduled jobs<br/>expiry · dispatch · reminders"] --> Services
        Services --> Cache[(Spring Cache)]
    end
    Repos --> PG[(PostgreSQL<br/>Flyway schema)]
    Cache --> Redis[(Redis)]
    Notify --> PG
```

Layering: `controller` → `service` → `repository` → `entity`, with `dto` + `mapper` at the edge,
`security`, `config`, `exception`, `validation`, `notification` and `job` as supporting packages.
Controllers never contain business logic and JPA entities are never returned from the API.
See [`docs/architecture.md`](docs/architecture.md) for design decisions.

## Folder structure

```text
02_EventSphere_Java_Spring_Boot/
├── .github/workflows/ci.yml        # build + unit + integration tests
├── docs/                           # architecture, database, API, setup guides
├── scripts/concurrency-check.sh    # SQL-level oversell demonstration
├── src/main/java/com/eventsphere/
│   ├── config/        # typed properties, cache, OpenAPI, request logging, clock
│   ├── security/      # JWT, filter, entry points, ticket token signing, security config
│   ├── controller/    # REST endpoints (/api/v1/...)
│   ├── service/       # business logic (+ service/payment: gateway port & simulator)
│   ├── repository/    # Spring Data JPA repositories, atomic update queries
│   ├── entity/        # JPA entities and enums
│   ├── dto/           # request/response records per module
│   ├── mapper/        # entity → DTO mapping
│   ├── exception/     # API exceptions + global handler
│   ├── validation/    # custom constraints and schedule validator
│   ├── notification/  # events, listener, e-mail abstraction, service
│   ├── job/           # scheduled background jobs
│   └── EventSphereApplication.java
├── src/main/resources/
│   ├── application.yml, application-dev.yml, application-prod.yml
│   └── db/migration (schema + reference data), db/seed (dev demo data)
├── src/test/java/com/eventsphere/
│   ├── unit/          # fast tests: JUnit 5 + Mockito
│   ├── integration/   # *IT: Spring Boot + MockMvc + Testcontainers PostgreSQL
│   └── support/       # test base class and fixtures
├── Dockerfile, docker-compose.yml, .env.example, .gitignore, pom.xml, LICENSE
```

## Prerequisites

- **Docker Desktop** (for the one-command setup and for the integration tests), or
- **JDK 21** and **Maven 3.9+**, plus a PostgreSQL 16 and Redis 7 instance for running locally.

## Installation and configuration

```bash
cd 02_EventSphere_Java_Spring_Boot
cp .env.example .env        # Windows PowerShell: Copy-Item .env.example .env
```

Edit `.env` and set real values. Generate the two secrets with `openssl rand -base64 48`
(they must decode to at least 32 bytes). Key variables:

| Variable | Purpose |
|---|---|
| `SPRING_PROFILES_ACTIVE` | `dev` loads demo data; `prod` loads none and logs JSON |
| `POSTGRES_*` | Database name, user, password, port |
| `REDIS_PASSWORD` | Redis password |
| `JWT_SECRET` | Base64 HMAC key for access tokens |
| `TICKET_TOKEN_SECRET` | Base64 HMAC key for ticket verification tokens |
| `JWT_ACCESS_TTL` / `JWT_REFRESH_TTL` | Token lifetimes (ISO-8601, e.g. `PT15M`, `P7D`) |
| `BOOKING_RESERVATION_TTL` | How long an unpaid reservation holds seats (default `PT15M`) |

No secret is committed: `.env` is git-ignored and the `prod` profile refuses to start without secrets.

## Running with Docker

```bash
docker compose up --build -d      # builds the app image and starts app + PostgreSQL + Redis
docker compose logs -f app        # follow logs; wait for "Started EventSphereApplication"
docker compose down               # stop (add -v to also delete the database volume)
```

Flyway migrations run automatically when the application starts.

## Running locally without Docker

```bash
# PostgreSQL and Redis must be running; then:
export DB_URL=jdbc:postgresql://localhost:5432/eventsphere DB_USERNAME=eventsphere DB_PASSWORD=...
export REDIS_HOST=localhost REDIS_PASSWORD=...
mvn spring-boot:run                       # dev profile by default (demo data, dev-only secrets)
```

Only infrastructure in Docker: `docker compose up -d postgres redis`.

## Database and migrations

- Schema: `src/main/resources/db/migration/V1__create_schema.sql`
- Reference data (roles, event categories): `V2__reference_data.sql`
- Development demo data: `src/main/resources/db/seed/V100__dev_seed_data.sql` (dev profile only)

Migrations run automatically on application start, and Hibernate only **validates** the schema (it never
creates or alters it). To apply migrations without starting the API, use the official Flyway Docker image
— the exact command and reset steps are in [`docs/setup-guide.md`](docs/setup-guide.md#5-database-migrations).

## Running the tests

```bash
mvn test       # unit tests only (no Docker needed)
mvn verify     # unit tests + integration tests (*IT) — Docker must be running for Testcontainers
```

| Suite | Count | What it covers |
|---|---|---|
| Unit (`src/test/.../unit`) | 41 | JWT issuing/expiry/tampering, ticket-token signing, schedule validation, password policy, decimal totals, booking rules, payment idempotency, refund rules, cache eviction |
| Integration (`*IT`) | 48 | Auth & refresh rotation, role protection, organizer ownership, event lifecycle & discovery, ticket categories, booking/expiry/cancellation, payments, tickets & check-in, refunds, event cancellation, reports, notifications & audit, **concurrency** |

The concurrency suite releases 10 threads at once against 5 remaining tickets and asserts exactly 5
bookings succeed and inventory ends at 0; it also proves 8 parallel payment confirmations issue tickets
once, and that one customer firing parallel requests cannot exceed the per-customer limit.

**Test execution status:** see [Known limitations](#known-limitations).

## API documentation (Swagger UI)

- Swagger UI: **http://localhost:8080/swagger-ui.html**
- OpenAPI JSON: http://localhost:8080/v3/api-docs
- Health: http://localhost:8080/actuator/health

In Swagger UI, call `POST /api/v1/auth/login`, copy `accessToken`, click **Authorize** and paste it.

## Demo accounts

Loaded only with the `dev` profile. **Fake development credentials — never use in production.**

| Role | Email | Password |
|---|---|---|
| Administrator | `admin@eventsphere.dev` | `Admin@12345` |
| Organizer (Pulse Live Entertainment) | `organizer@eventsphere.dev` | `Organizer@12345` |
| Organizer (TechWave Events) | `techwave@eventsphere.dev` | `Organizer@12345` |
| Organizer (Arena Sports Group) | `arena@eventsphere.dev` | `Organizer@12345` |
| Customer | `customer@eventsphere.dev` | `Customer@12345` |
| Customer | `sara.demo@eventsphere.dev` | `Customer@12345` |
| Customer | `liam.demo@eventsphere.dev` | `Customer@12345` |

Seed data: 3 verified organizers, 5 venues, 9 events across 8 categories (one draft, one cancelled),
17 ticket categories, 6 bookings (confirmed, pending, cancelled), 5 payments and 10 tickets (one
already checked in). Event dates are relative to the time the migration runs, so they stay in the future.

## API examples

```bash
BASE=http://localhost:8080/api/v1

# Log in
TOKEN=$(curl -s -X POST $BASE/auth/login -H 'Content-Type: application/json' \
  -d '{"email":"customer@eventsphere.dev","password":"Customer@12345"}' | jq -r .accessToken)

# Discover events in Karachi, cheapest first
curl -s "$BASE/events?city=Karachi&sort=price&size=5"

# Reserve 2 General Admission tickets for "Neon Nights Live Concert"
curl -s -X POST $BASE/bookings -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"eventId":"00000000-0000-0000-0040-000000000001",
       "items":[{"ticketCategoryId":"00000000-0000-0000-0050-000000000001","quantity":2}]}'

# Start a payment (idempotent), then simulate approval
curl -s -X POST $BASE/payments -H "Authorization: Bearer $TOKEN" -H 'Idempotency-Key: demo-key-0001' \
  -H 'Content-Type: application/json' -d '{"bookingId":"<booking id>"}'
curl -s -X POST $BASE/payments/<payment id>/simulate-success -H "Authorization: Bearer $TOKEN"

# My tickets (each includes a verificationToken and qrCodeUrl)
curl -s $BASE/tickets -H "Authorization: Bearer $TOKEN"
```

Full request/response examples: [`docs/api-documentation.md`](docs/api-documentation.md).

## Booking workflow

```mermaid
sequenceDiagram
    autonumber
    actor C as Customer
    participant API as BookingService
    participant DB as PostgreSQL
    C->>API: POST /bookings {eventId, items}
    API->>DB: SELECT event FOR SHARE (blocks concurrent cancellation)
    API->>API: event published, scheduled, booking window open?
    API->>DB: SELECT user FOR UPDATE (serialises this customer's requests)
    API->>API: categories belong to event, on sale, per-customer limit
    loop each category, ascending id
        API->>DB: UPDATE ticket_categories SET remaining = remaining - q<br/>WHERE id = ? AND active AND remaining >= q
        DB-->>API: 1 row (reserved) or 0 rows (sold out → rollback, 422)
    end
    API->>DB: INSERT booking (PENDING, expires_at = now + 15 min) + items
    API-->>C: 201 Created {status: PENDING, expiresAt}
    Note over API,DB: Unpaid? BookingExpiryJob locks the booking, releases seats,<br/>marks it EXPIRED and fails any open payment.
```

Business rules: cancelled or unpublished events never accept bookings; sales only inside each
category's sales window; per-customer limits include existing pending and confirmed bookings; a pending
booking can be cancelled by its customer (seats released immediately); a confirmed booking is cancelled
through a refund request.

## Simulated payment workflow

```mermaid
stateDiagram-v2
    [*] --> PENDING: POST /payments (Idempotency-Key)
    PENDING --> SUCCESS: simulate-success<br/>(booking CONFIRMED, tickets issued)
    PENDING --> FAILED: simulate-failure<br/>(booking stays PENDING, retry allowed)
    PENDING --> FAILED: reservation expired / booking cancelled / event cancelled
    SUCCESS --> REFUNDED: refund processed
```

- `POST /payments` requires an `Idempotency-Key` header. Replaying the key returns the same payment
  (HTTP 200); a key reused for another booking is rejected (409). A booking has at most one open payment
  and at most one captured payment (both enforced by partial unique indexes).
- Confirmation locks the booking, then the payment, so it is serialised against expiry, cancellation and
  parallel duplicate requests. Calling `simulate-success` twice returns the same result and never issues
  extra tickets.
- Payment logic lives in `PaymentService`; the gateway is an interface (`PaymentGateway`) with a
  credential-free `SimulatedPaymentGateway`.

## Ticket verification workflow

1. On payment success, one ticket is created per seat (`TKT-…` code).
2. The ticket's verification token is `base64url(ticketId).base64url(HMAC-SHA256(ticketId))`. It is
   derived, not stored, cannot be forged without `TICKET_TOKEN_SECRET`, and is rendered as a QR code at
   `GET /api/v1/tickets/{id}/qr`.
3. Door staff (organizer of that event, or admin) call `POST /api/v1/tickets/verify` with the scanned
   token. The response is `VALID`, `ALREADY_USED`, `REFUNDED`, `CANCELLED`, `EVENT_CANCELLED` or
   `INVALID` — forged tokens and tickets of other organizers both return `INVALID` with no details.
4. `POST /api/v1/tickets/{id}/check-in` marks the ticket `USED` with a single conditional UPDATE
   (`… WHERE status = 'VALID'`); a second scan returns 409 `TICKET_ALREADY_USED`.

## Known limitations

- **Build and test execution status.** The project was generated in a sandbox whose network policy
  blocked Maven Central, so the Maven build and the JUnit/Testcontainers suites could not be executed
  there. What was verified in that environment: all Flyway migrations and the demo seed data were applied
  to a real PostgreSQL 16; every report query was executed against the seeded data; the oversell guard
  was exercised with 10 concurrent PostgreSQL sessions against 5 tickets (exactly 5 succeeded, inventory
  ended at 0, and the `CHECK` constraint rejected negative stock); all main and test sources were
  type-checked with `javac` against API stubs; and 17 framework-free unit tests (domain rules, schedule
  validation, password policy, ticket-token signing) were run and passed. Run `mvn verify` locally or
  let GitHub Actions run it to execute the full suite of 89 tests.
- Reserved seating (seat maps) is not implemented; the system uses general admission per ticket category.
  It is designed as an extension: a `seats` table keyed by category with a `(event_id, seat_label)`
  unique constraint and per-seat reservation rows.
- Payments and refunds are simulated; there is no real provider, webhook handling or partial refunds.
- E-mail delivery is a logging implementation of `EmailSender`; plug in SMTP/a provider for real delivery.
- Event cancellation settles all bookings in one transaction; very large events would warrant a batched,
  resumable job.
- Rate limiting, account e-mail verification and password reset by e-mail are not included.
