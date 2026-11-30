# EventSphere — API Documentation

Base URL: `http://localhost:8080/api/v1` · Interactive docs: `http://localhost:8080/swagger-ui.html`

- Authenticate with `Authorization: Bearer <accessToken>`.
- Request and response bodies are JSON; timestamps are ISO-8601 UTC (`2026-12-01T18:00:00Z`); money is a
  decimal number with two places.
- Lists are paginated with `page` (0-based) and `size` (max 100) and return
  `{ "content": [...], "page": 0, "size": 20, "totalElements": 42, "totalPages": 3 }`.
- Errors use the format described in [`architecture.md`](architecture.md#8-error-model).

Roles: **A** = ADMIN, **O** = ORGANIZER (own events only unless admin), **C** = CUSTOMER, **Any** =
any authenticated user, **Public** = no token needed.

## 1. Endpoint reference

### Authentication

| Method | Path | Access | Description |
|---|---|---|---|
| POST | `/auth/register` | Public | Create a customer account; returns tokens |
| POST | `/auth/login` | Public | Returns access + refresh token |
| POST | `/auth/refresh` | Public | Rotate refresh token, get new pair |
| POST | `/auth/logout` | Any | Revoke a refresh token |
| GET | `/auth/me` | Any | Current user |
| PUT | `/users/me` | Any | Update name/phone |
| POST | `/users/me/password` | Any | Change password (revokes all refresh tokens) |

### Administration

| Method | Path | Access | Description |
|---|---|---|---|
| GET | `/admin/users?q=&status=&role=` | A | Search users |
| GET | `/admin/users/{id}` | A | User details |
| PUT | `/admin/users/{id}/status` | A | `{status, reason}` — status ACTIVE, SUSPENDED or DEACTIVATED |
| PUT | `/admin/users/{id}/roles` | A | `{roles: [ADMIN, ORGANIZER, CUSTOMER]}` |
| GET | `/admin/audit-logs?entityType=&entityId=&action=&actorId=&from=&to=` | A | Audit trail |

### Organizers

| Method | Path | Access | Description |
|---|---|---|---|
| POST | `/organizers` | Any | Apply (status PENDING) |
| GET | `/organizers/me` | Any | Own organizer profile |
| GET | `/organizers?status=` | A | List organizers |
| GET | `/organizers/{id}` | Any | Verified profiles; owner/admin see any state |
| PUT | `/organizers/{id}` | Owner, A | Update business details |
| POST | `/organizers/{id}/verification` | A | `{approve, note}` — approval grants the ORGANIZER role |
| POST | `/organizers/{id}/suspend` · `/activate` | A | Suspend / re-activate |

### Venues

| Method | Path | Access | Description |
|---|---|---|---|
| POST | `/venues` | A, O | Create |
| GET | `/venues?city=&includeInactive=` | Public | List (inactive only for admins) |
| GET | `/venues/{id}` | Public | Details |
| PUT | `/venues/{id}` | A | Update (capacity cannot go below a scheduled event) |
| POST | `/venues/{id}/deactivate` | A | Soft delete |

### Events and ticket categories

| Method | Path | Access | Description |
|---|---|---|---|
| GET | `/events?q=&category=&city=&from=&to=&minPrice=&maxPrice=&organizerId=&sort=` | Public | Discover published, scheduled events. `sort`: `date`, `-date`, `price`, `-price`, `title`, `-title` |
| GET | `/events/{id}` | Public | Details + live ticket availability (owners also see drafts) |
| GET | `/event-categories` | Public | Category list |
| POST | `/events` | O (verified) | Create (DRAFT) |
| PUT | `/events/{id}` | O, A | Update |
| POST | `/events/{id}/publish` · `/unpublish` | O, A | Change visibility |
| POST | `/events/{id}/cancel` | O, A | `{reason}` — cancels reservations, refunds paid bookings |
| GET | `/manage/events?...&publicationStatus=&status=` | O, A | Events I manage (incl. drafts) |
| GET | `/events/{id}/ticket-categories` | Public | Categories with remaining quantity |
| POST | `/events/{id}/ticket-categories` | O, A | Create category |
| PUT | `/ticket-categories/{id}` | O, A | Update (total cannot drop below sold) |
| DELETE | `/ticket-categories/{id}` | O, A | Deactivate (soft) |

### Bookings, payments, tickets, refunds

| Method | Path | Access | Description |
|---|---|---|---|
| POST | `/bookings` | C | Reserve tickets (PENDING, expires after 15 min) |
| GET | `/bookings?eventId=&status=` | Any | Own history; with `eventId`, organizers/admins see that event's bookings |
| GET | `/bookings/{id}` | Owner, O, A | Details |
| POST | `/bookings/{id}/cancel` | Owner, A | Cancel an unpaid reservation |
| POST | `/payments` (header `Idempotency-Key`) | Owner | Start payment |
| GET | `/payments?managed=` | Any | Own payments; `managed=true` for organizer/admin view |
| GET | `/payments/{id}` | Owner, O, A | Details |
| POST | `/payments/{id}/simulate-success` | Owner, A | Approve → booking CONFIRMED, tickets issued |
| POST | `/payments/{id}/simulate-failure` | Owner, A | `{reason}` → payment FAILED |
| GET | `/tickets` · `/tickets/{id}` | Owner | My tickets incl. `verificationToken` |
| GET | `/tickets/{id}/qr` | Owner | PNG QR code |
| POST | `/tickets/verify` | O, A | `{token}` → verification result |
| POST | `/tickets/{id}/check-in` | O, A | Mark USED (once) |
| GET | `/events/{id}/attendees?status=` | O, A | Attendee tickets (name only) |
| POST | `/refunds` | Owner | `{bookingId, reason}` |
| GET | `/refunds?managed=&status=` | Any | Own refunds / managed view |
| GET | `/refunds/{id}` | Owner, O, A | Details |
| POST | `/refunds/{id}/approve` · `/reject` | O, A | `{note}` |
| POST | `/refunds/{id}/process` | O, A | Execute an APPROVED refund |

### Reports and notifications

| Method | Path | Access | Description |
|---|---|---|---|
| GET | `/reports/organizer?organizerId=` | O (own), A (any) | Events, bookings, tickets, revenue, refunds, revenue by event |
| GET | `/reports/event/{id}` | O, A | Bookings, sold/remaining, attendance, revenue by category |
| GET | `/reports/admin` | A | Platform totals, refunds, popular events, monthly bookings |
| GET | `/notifications` | Any | My notifications |
| POST | `/notifications/{id}/read` | Owner | Mark as read |

## 2. Examples

### Register

```http
POST /api/v1/auth/register
Content-Type: application/json

{ "email": "nadia@example.com", "password": "Sunshine2026", "fullName": "Nadia Example", "phone": "+92 300 0000000" }
```

```json
201 Created
{
  "tokenType": "Bearer",
  "accessToken": "eyJhbGciOiJIUzI1NiJ9...",
  "accessTokenExpiresAt": "2026-11-19T10:30:00Z",
  "refreshToken": "q2b0...k9",
  "refreshTokenExpiresAt": "2026-11-26T10:15:00Z",
  "user": { "id": "4b1c...", "email": "nadia@example.com", "fullName": "Nadia Example",
            "status": "ACTIVE", "roles": ["CUSTOMER"], "createdAt": "2026-11-19T10:15:00Z" }
}
```

Validation failure:

```json
400 Bad Request
{ "status": 400, "error": "Bad Request", "code": "VALIDATION_FAILED", "message": "Request validation failed",
  "path": "/api/v1/auth/register",
  "violations": [ { "field": "password", "message": "must be 8-72 characters and contain upper-case, lower-case and a digit" } ] }
```

### Create an event and a ticket category (organizer)

```http
POST /api/v1/events
Authorization: Bearer <organizer token>

{ "title": "Indie Rooftop Sessions", "description": "Three bands, one skyline.",
  "categoryId": "00000000-0000-0000-0001-000000000001", "venueId": "00000000-0000-0000-0030-000000000003",
  "startsAt": "2027-02-14T17:00:00Z", "endsAt": "2027-02-14T22:00:00Z",
  "bookingOpensAt": "2026-12-01T00:00:00Z", "bookingClosesAt": "2027-02-14T15:00:00Z",
  "capacity": 800, "currency": "USD" }
```

```http
POST /api/v1/events/{eventId}/ticket-categories

{ "name": "Early Bird", "price": 29.00, "totalQuantity": 200, "maxPerCustomer": 4,
  "salesStartsAt": "2026-12-01T00:00:00Z", "salesEndsAt": "2027-01-01T00:00:00Z" }
```

Then `POST /api/v1/events/{eventId}/publish`.

### Discover events

```http
GET /api/v1/events?category=CONFERENCE&city=lahore&from=2026-12-01T00:00:00Z&sort=price&page=0&size=10
```

```json
{ "content": [ { "id": "00000000-0000-0000-0040-000000000002", "title": "DevSummit Asia 2027",
    "categoryCode": "CONFERENCE", "organizerName": "TechWave Events", "venueName": "Expo Convention Centre",
    "city": "Lahore", "country": "Pakistan", "startsAt": "2027-01-03T10:00:00Z", "fromPrice": 99.00,
    "currency": "USD", "status": "SCHEDULED", "publicationStatus": "PUBLISHED" } ],
  "page": 0, "size": 10, "totalElements": 1, "totalPages": 1 }
```

### Reserve tickets

```http
POST /api/v1/bookings
Authorization: Bearer <customer token>

{ "eventId": "00000000-0000-0000-0040-000000000002",
  "items": [ { "ticketCategoryId": "00000000-0000-0000-0050-000000000004", "quantity": 2 } ] }
```

```json
201 Created
{ "id": "9f0e...", "reference": "BK-7QK2M9XPLD", "eventTitle": "DevSummit Asia 2027", "status": "PENDING",
  "totalAmount": 298.00, "currency": "USD", "expiresAt": "2026-11-19T10:30:00Z",
  "items": [ { "ticketCategoryName": "Standard", "quantity": 2, "unitPrice": 149.00, "lineTotal": 298.00 } ] }
```

Sold out:

```json
422 Unprocessable Entity
{ "code": "INSUFFICIENT_INVENTORY", "message": "Not enough tickets remaining for 'Standard'." }
```

Other booking error codes: `BOOKING_CLOSED`, `EVENT_CANCELLED`, `SALES_CLOSED`, `PURCHASE_LIMIT_EXCEEDED`
(422), `INVALID_TICKET_CATEGORY` (400).

### Pay

```http
POST /api/v1/payments
Authorization: Bearer <customer token>
Idempotency-Key: 2f8c1a1e-checkout-1

{ "bookingId": "9f0e..." }
```

```json
201 Created   (200 OK with the same body when the key is replayed)
{ "id": "a51d...", "reference": "PAY-H8M2QK4RT7ZXCV", "bookingReference": "BK-7QK2M9XPLD",
  "amount": 298.00, "currency": "USD", "status": "PENDING" }
```

```http
POST /api/v1/payments/a51d.../simulate-success
```

```json
200 OK
{ "id": "a51d...", "status": "SUCCESS", "gatewayReference": "SIM-3F9A2C1B-7D4E", "processedAt": "2026-11-19T10:17:02Z" }
```

Errors: `BOOKING_ALREADY_PAID` (409), `PAYMENT_NOT_PENDING` (409), `IDEMPOTENCY_KEY_REUSED` (409),
`RESERVATION_EXPIRED` / `BOOKING_NOT_PAYABLE` (422), missing header (400). If the reservation expired
before confirmation, `simulate-success` returns `status: FAILED, failureReason: "Reservation expired"`.

### Tickets, verification and check-in

```http
GET /api/v1/tickets
```

```json
{ "content": [ { "id": "c3e2...", "ticketCode": "TKT-9K2MQ7ZP4XLA", "eventTitle": "DevSummit Asia 2027",
  "ticketCategory": "Standard", "status": "VALID",
  "verificationToken": "w-K2...Xg.kq3Q...0A",
  "qrCodeUrl": "http://localhost:8080/api/v1/tickets/c3e2.../qr" } ] }
```

```http
POST /api/v1/tickets/verify
Authorization: Bearer <organizer token>

{ "token": "w-K2...Xg.kq3Q...0A" }
```

```json
{ "result": "VALID", "admissible": true, "ticketId": "c3e2...", "ticketCode": "TKT-9K2MQ7ZP4XLA",
  "eventTitle": "DevSummit Asia 2027", "ticketCategory": "Standard", "status": "VALID",
  "message": "Ticket is valid for entry" }
```

`POST /api/v1/tickets/c3e2.../check-in` → `200 { "result": "VALID", "status": "USED", "message": "Checked in" }`;
a second call → `409 { "code": "TICKET_ALREADY_USED" }`. Unknown or forged tokens → `{ "result": "INVALID", "admissible": false }`.

### Refunds

```http
POST /api/v1/refunds            { "bookingId": "9f0e...", "reason": "Cannot attend" }   → 201 REQUESTED
POST /api/v1/refunds/{id}/approve  { "note": "Within policy" }                          → 200 APPROVED
POST /api/v1/refunds/{id}/process                                                       → 200 PROCESSED
```

Processing marks the payment and booking `REFUNDED`, the tickets `REFUNDED` (no longer admissible) and
returns the seats to sale. Errors: `REFUND_ALREADY_EXISTS`, `INVALID_REFUND_STATE`,
`REFUND_ALREADY_PROCESSED` (409); `BOOKING_NOT_REFUNDABLE`, `EVENT_ALREADY_STARTED`,
`TICKET_ALREADY_USED` (422).

### Event report

```http
GET /api/v1/reports/event/00000000-0000-0000-0040-000000000002
```

```json
{ "eventId": "00000000-0000-0000-0040-000000000002", "title": "DevSummit Asia 2027", "capacity": 4000,
  "bookings": { "total": 1, "pending": 0, "confirmed": 1, "cancelled": 0, "expired": 0, "refunded": 0 },
  "ticketsSold": 1, "ticketsRemaining": 3999, "attendance": 1, "attendanceRate": 100.0,
  "grossRevenue": 149.00, "refundedAmount": 0,
  "categories": [ { "name": "Early Bird", "price": 99.00, "totalQuantity": 500, "remainingQuantity": 500, "ticketsSold": 0, "revenue": 0 },
                  { "name": "Standard", "price": 149.00, "totalQuantity": 3000, "remainingQuantity": 2999, "ticketsSold": 1, "revenue": 149.00 },
                  { "name": "Premium", "price": 299.00, "totalQuantity": 500, "remainingQuantity": 500, "ticketsSold": 0, "revenue": 0 } ] }
```
