# EventSphere — Architecture

This document explains how the application is structured and why the important design decisions were
made. It is written for a developer joining the project.

## 1. System context

```mermaid
flowchart TB
    subgraph Clients
        Web["Web / mobile front-end<br/>(not part of this repo)"]
        Staff[Door-staff scanner]
        Swagger[Swagger UI]
    end
    subgraph Runtime[Docker Compose]
        App["EventSphere API<br/>Spring Boot 3.4 / Java 21"]
        PG[(PostgreSQL 16)]
        Redis[(Redis 7)]
    end
    Web & Staff & Swagger -->|REST + JWT| App
    App -->|JPA / JDBC, Flyway| PG
    App -->|Spring Cache| Redis
    App -.->|EmailSender port| Mail["E-mail provider<br/>(dev: log output)"]
    App -.->|PaymentGateway port| Pay["Payment provider<br/>(simulated)"]
```

## 2. Layers and packages

| Package | Responsibility | Rules |
|---|---|---|
| `controller` | HTTP mapping, `@Valid` request DTOs, status codes, `@PreAuthorize` | No business logic, no entities in responses |
| `service` | Business rules, transactions, locking, auditing, publishing notification events | One service per aggregate/workflow; services stay small (e.g. `BookingService`, `BookingLifecycle`, `BookingExpirationService`, `InventoryService` are separate) |
| `service.payment` | `PaymentGateway` port and `SimulatedPaymentGateway` adapter | Swappable without touching booking/payment services |
| `repository` | Spring Data JPA repositories, JPQL for atomic updates and row locks | Inventory changes only via conditional `UPDATE` statements |
| `entity` | JPA entities with small, intention-revealing domain methods (`booking.confirm()`, `event.isBookable(now)`) | Getters/setters only where mutation is legitimate |
| `dto`, `mapper` | Java records for requests/responses, static/hand-written mappers | API contract decoupled from persistence |
| `security` | JWT service and filter, user details, entry point/denied handler, ticket-token HMAC, `SecurityConfig` | Stateless, no sessions |
| `exception` | `ApiException` hierarchy and `GlobalExceptionHandler` | Uniform `ApiError` body; internals never leak |
| `validation` | `@StrongPassword`, `EventScheduleValidator` | Cross-field rules in one place |
| `notification` | `NotificationEvent`, after-commit async listener, `NotificationService`, `EmailSender` | Never affects the triggering transaction |
| `job` | Scheduled jobs (expiry, dispatch, reminders, token cleanup) | Each unit of work in its own transaction |
| `config` | Typed `AppProperties`, cache, OpenAPI, request logging, `Clock` | — |

Constructor injection is used everywhere; `Clock` is injected so time-based rules are testable.

## 3. Security design

```mermaid
sequenceDiagram
    participant C as Client
    participant F as JwtAuthenticationFilter
    participant DB as users table
    participant S as Controller + @PreAuthorize
    C->>F: Authorization: Bearer <jwt>
    F->>F: verify HS256 signature, issuer, expiry
    F->>DB: load user by id (status + roles)
    alt active
        F->>S: SecurityContext = AppUserPrincipal(roles)
        S->>S: URL rules → method rules → ownership (EventAccessPolicy)
    else expired / invalid / suspended
        F-->>C: 401 with code TOKEN_EXPIRED, INVALID_TOKEN or ACCOUNT_DISABLED
    end
```

- **Access tokens**: HS256 JWT, 15 minutes, subject = user id. The user is re-read on every request so a
  suspension or role change takes effect immediately instead of when the token expires.
- **Refresh tokens**: 384-bit random opaque strings; only their SHA-256 hash is stored. Every refresh
  rotates the token. Presenting an already-rotated token is treated as theft and **revokes every token of
  that user** (the revocation is committed even though the request fails). Logout and password change
  revoke tokens.
- **Passwords**: BCrypt (cost 10), policy enforced by `@StrongPassword` (8–72 chars, mixed case, digit).
- **Authorization in three layers**: coarse URL rules in `SecurityConfig` (e.g. `/api/v1/admin/**` →
  ADMIN), `@PreAuthorize` on controller methods, and ownership checks in services through
  `EventAccessPolicy` (admins manage everything; organizers only events of their own verified organizer
  profile). Resources a caller may not see are reported as 404 so their existence is not leaked.
- **Ticket tokens** are HMAC-SHA256 signatures over the ticket id with a separate secret, compared in
  constant time. Nothing secret is stored; status is always decided by the database.
- **Error hygiene**: `server.error.include-*` disabled; the global handler logs full detail server-side
  and returns a generic message for unexpected errors. Request DTOs mask passwords/tokens in `toString`.

## 4. Consistency and concurrency

### 4.1 Overselling is impossible

Seat inventory lives in `ticket_categories.remaining_quantity` and is changed **only** by
`InventoryService` using single conditional statements:

```sql
UPDATE ticket_categories
   SET remaining_quantity = remaining_quantity - :qty, version = version + 1
 WHERE id = :id AND active AND remaining_quantity >= :qty;   -- 0 rows ⇒ sold out
```

PostgreSQL row-locks the category for the update and re-evaluates the `WHERE` clause after any competing
writer commits, so the check and decrement are one atomic step. A `CHECK (remaining_quantity BETWEEN 0
AND total_quantity)` constraint is a second line of defence. Multi-category bookings reserve in ascending
id order (no deadlocks) and any failure rolls back all lines.

*Why not optimistic locking on the category?* Under a flash sale every buyer would collide on the same
version and most would retry; the conditional update lets all buyers succeed until stock runs out without
retries. The `@Version` column still protects organizer edits from overwriting concurrent reservations.

### 4.2 Lock ordering

| Workflow | Locks (in order) |
|---|---|
| Create booking | event `FOR SHARE` → customer `FOR UPDATE` → category rows (conditional UPDATE) |
| Pay / fail payment | booking `FOR UPDATE` → payment `FOR UPDATE` |
| Expire / cancel booking | booking `FOR UPDATE` → category rows |
| Process refund | booking → refund → payment |
| Edit ticket categories | event `FOR UPDATE` → category rows |
| Cancel event | event `FOR UPDATE` → each booking `FOR UPDATE` (ascending id) |

The shared lock on the event lets any number of bookings proceed together while guaranteeing that a
cancellation or unpublish waits for in-flight bookings and that bookings waiting behind it see the new
status. The per-customer lock makes the "max tickets per customer" check race-free.

### 4.3 Idempotency

- `POST /payments` requires `Idempotency-Key` (unique column); replays return the original payment.
- Partial unique indexes: one `PENDING` payment per booking; one `SUCCESS/REFUNDED` payment per booking;
  one non-rejected refund per payment; one reminder per user and event.
- `simulate-success` on an already successful payment returns it unchanged; ticket issuance checks for
  existing tickets; check-in is a conditional update (`WHERE status = 'VALID'`).
- The expiry job re-checks status under the row lock, so it is safe on many instances.

### 4.4 Transactions

Every state change that spans several tables runs in one `@Transactional` service method: payment
success (payment + booking + tickets + audit), refund processing (refund + payment + booking + tickets +
inventory + audit), event cancellation (event + every booking + payments + refunds + tickets). Helper
services that must never run alone (`InventoryService`, `BookingLifecycle`, `TicketIssuanceService`) use
`Propagation.MANDATORY`. Audit rows are written in the same transaction, so the audit trail matches what
was committed; the failed-login audit is the deliberate exception (login is not wrapped in a transaction).

## 5. Caching

| Cache | Content | TTL | Invalidation |
|---|---|---|---|
| `publicEvents` | Static details of published events (`EventDetailsResponse`) | 10 min | after-commit eviction on event update/publish/unpublish/cancel and ticket-category changes; full clear on venue update |
| `eventCategories` | Category reference list | 6 h | reference data (migration-managed) |

Live availability is **never cached**: the event endpoint combines cached static details with a fresh
query of ticket categories. Eviction is registered as an after-commit transaction callback so a concurrent
reader cannot re-populate the cache with pre-commit data. Each cache uses a typed Jackson serializer (Java
records are final, so polymorphic typing is avoided). Tests run with `spring.cache.type=none`.

## 6. Background processing

| Job | Schedule | Behaviour |
|---|---|---|
| `BookingExpiryJob` | every 60 s (`BOOKING_EXPIRY_INTERVAL_MS`) | finds `PENDING` bookings past `expires_at` (partial index), expires each in its own transaction: releases seats, fails open payment, audits, notifies |
| `NotificationDispatchJob` | every 30 s | delivers `PENDING` notifications through `EmailSender`; up to 5 attempts, then `FAILED` |
| `EventReminderJob` | hourly (`EVENT_REMINDER_CRON`) | prepares one `EVENT_REMINDER` per confirmed attendee for events starting within 24 h (idempotent via unique index) |
| `RefreshTokenCleanupJob` | daily 03:30 UTC | deletes refresh tokens expired for more than 30 days |

Notifications are produced by business services as `NotificationEvent`s and stored by an `@Async`
`@TransactionalEventListener(AFTER_COMMIT)`: a rolled-back booking never produces a "confirmed" message
and a notification failure never rolls back a booking. Together with the dispatcher this is an
outbox-style design.

## 7. Observability

- `RequestLoggingFilter` assigns/propagates `X-Request-Id`, puts it in the MDC and logs one access line
  per API call (method, path, status, duration) — never bodies or headers.
- `prod` profile: Spring Boot structured logging (`ecs` JSON); Docker Compose sets it for the container.
- Actuator: `/actuator/health` (DB + Redis indicators; details for admins), `/health/liveness`,
  `/health/readiness`, `/actuator/info`. Nothing else is exposed.

## 8. Error model

All errors share one shape:

```json
{
  "timestamp": "2026-11-19T10:15:30Z",
  "status": 422,
  "error": "Unprocessable Entity",
  "code": "INSUFFICIENT_INVENTORY",
  "message": "Not enough tickets remaining for 'VIP'.",
  "path": "/api/v1/bookings",
  "violations": [ { "field": "items[0].quantity", "message": "must be greater than or equal to 1" } ]
}
```

| Status | Used for |
|---|---|
| 400 | malformed JSON, bean-validation failures, invalid dates/sales windows, bad idempotency key |
| 401 | missing/invalid/expired token, wrong credentials |
| 403 | role or ownership violation, suspended account at login |
| 404 | unknown resource, or a resource the caller may not see |
| 409 | duplicates and invalid state transitions (already paid, already checked in, refund exists, optimistic-lock conflict) |
| 422 | business rule violations (sold out, sales closed, limit exceeded, event cancelled) |
| 500 | unexpected errors (generic message only) |

## 9. Extension points

- **Real payments**: implement `PaymentGateway` (e.g. Stripe adapter) and add a webhook controller that
  calls the same confirmation path.
- **Reserved seating**: add `seats` (per event/category, unique label) and reserve seat rows with the same
  conditional-update technique; `booking_items` would reference seats.
- **E-mail**: implement `EmailSender` with Spring Mail.
- **Horizontal scaling**: the API is stateless; jobs are safe to run on several instances (row locks +
  idempotent operations), Redis is shared.
