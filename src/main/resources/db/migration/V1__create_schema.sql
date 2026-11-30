-- =====================================================================
-- EventSphere core schema
-- Conventions: UUID primary keys, timestamptz (stored in UTC),
-- numeric(12,2) for money, optimistic-lock "version" columns on
-- aggregates that are updated concurrently.
-- =====================================================================

-- ---------- Identity & access ---------------------------------------
CREATE TABLE roles (
    id          UUID PRIMARY KEY,
    name        VARCHAR(30) NOT NULL UNIQUE
);

CREATE TABLE users (
    id              UUID PRIMARY KEY,
    email           VARCHAR(255) NOT NULL,
    password_hash   VARCHAR(100) NOT NULL,
    full_name       VARCHAR(150) NOT NULL,
    phone           VARCHAR(30),
    status          VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    created_at      TIMESTAMPTZ  NOT NULL,
    updated_at      TIMESTAMPTZ  NOT NULL,
    version         BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT ck_users_status CHECK (status IN ('ACTIVE', 'SUSPENDED', 'DEACTIVATED'))
);
-- Emails are unique case-insensitively
CREATE UNIQUE INDEX ux_users_email_lower ON users (LOWER(email));

CREATE TABLE user_roles (
    user_id     UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    role_id     UUID NOT NULL REFERENCES roles (id),
    PRIMARY KEY (user_id, role_id)
);

CREATE TABLE refresh_tokens (
    id              UUID PRIMARY KEY,
    user_id         UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    token_hash      VARCHAR(64)  NOT NULL UNIQUE,   -- SHA-256 hex, raw token is never stored
    expires_at      TIMESTAMPTZ  NOT NULL,
    revoked_at      TIMESTAMPTZ,
    replaced_by_id  UUID,
    created_at      TIMESTAMPTZ  NOT NULL
);
CREATE INDEX ix_refresh_tokens_user ON refresh_tokens (user_id);

-- ---------- Organizers ----------------------------------------------
CREATE TABLE organizers (
    id                   UUID PRIMARY KEY,
    user_id              UUID         NOT NULL UNIQUE REFERENCES users (id),
    business_name        VARCHAR(150) NOT NULL,
    business_email       VARCHAR(255) NOT NULL,
    business_phone       VARCHAR(30),
    website              VARCHAR(255),
    description          VARCHAR(2000),
    verification_status  VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    active               BOOLEAN      NOT NULL DEFAULT TRUE,
    verified_at          TIMESTAMPTZ,
    created_at           TIMESTAMPTZ  NOT NULL,
    updated_at           TIMESTAMPTZ  NOT NULL,
    version              BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT ck_organizers_verification CHECK (verification_status IN ('PENDING', 'VERIFIED', 'REJECTED'))
);
CREATE INDEX ix_organizers_status ON organizers (verification_status);

-- ---------- Catalogue -----------------------------------------------
CREATE TABLE event_categories (
    id           UUID PRIMARY KEY,
    code         VARCHAR(40)  NOT NULL UNIQUE,
    name         VARCHAR(80)  NOT NULL,
    description  VARCHAR(500)
);

CREATE TABLE venues (
    id            UUID PRIMARY KEY,
    name          VARCHAR(150) NOT NULL,
    address_line  VARCHAR(255) NOT NULL,
    city          VARCHAR(100) NOT NULL,
    country       VARCHAR(100) NOT NULL,
    capacity      INTEGER      NOT NULL,
    description   VARCHAR(2000),
    facilities    VARCHAR(1000),
    active        BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMPTZ  NOT NULL,
    updated_at    TIMESTAMPTZ  NOT NULL,
    version       BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT ck_venues_capacity CHECK (capacity > 0)
);
CREATE INDEX ix_venues_city ON venues (LOWER(city));

CREATE TABLE events (
    id                  UUID PRIMARY KEY,
    organizer_id        UUID          NOT NULL REFERENCES organizers (id),
    category_id         UUID          NOT NULL REFERENCES event_categories (id),
    venue_id            UUID          NOT NULL REFERENCES venues (id),
    title               VARCHAR(200)  NOT NULL,
    description         VARCHAR(5000),
    starts_at           TIMESTAMPTZ   NOT NULL,
    ends_at             TIMESTAMPTZ   NOT NULL,
    booking_opens_at    TIMESTAMPTZ   NOT NULL,
    booking_closes_at   TIMESTAMPTZ   NOT NULL,
    status              VARCHAR(20)   NOT NULL DEFAULT 'SCHEDULED',
    publication_status  VARCHAR(20)   NOT NULL DEFAULT 'DRAFT',
    capacity            INTEGER       NOT NULL,
    min_price           NUMERIC(12,2),               -- denormalised "from" price of active ticket categories
    currency            VARCHAR(3)    NOT NULL DEFAULT 'USD',
    published_at        TIMESTAMPTZ,
    cancelled_at        TIMESTAMPTZ,
    cancellation_reason VARCHAR(500),
    created_at          TIMESTAMPTZ   NOT NULL,
    updated_at          TIMESTAMPTZ   NOT NULL,
    version             BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT ck_events_status       CHECK (status IN ('SCHEDULED', 'CANCELLED', 'COMPLETED')),
    CONSTRAINT ck_events_publication  CHECK (publication_status IN ('DRAFT', 'PUBLISHED', 'UNPUBLISHED')),
    CONSTRAINT ck_events_dates        CHECK (ends_at > starts_at),
    CONSTRAINT ck_events_booking_win  CHECK (booking_closes_at > booking_opens_at AND booking_closes_at <= ends_at),
    CONSTRAINT ck_events_capacity     CHECK (capacity > 0)
);
-- Discovery queries filter on publication/status and sort by date or price
CREATE INDEX ix_events_discovery  ON events (publication_status, status, starts_at);
CREATE INDEX ix_events_organizer  ON events (organizer_id);
CREATE INDEX ix_events_category   ON events (category_id);
CREATE INDEX ix_events_venue      ON events (venue_id);
CREATE INDEX ix_events_min_price  ON events (min_price);
CREATE INDEX ix_events_title_lower ON events (LOWER(title));

CREATE TABLE ticket_categories (
    id                  UUID PRIMARY KEY,
    event_id            UUID          NOT NULL REFERENCES events (id),
    name                VARCHAR(80)   NOT NULL,
    description         VARCHAR(500),
    price               NUMERIC(12,2) NOT NULL,
    total_quantity      INTEGER       NOT NULL,
    remaining_quantity  INTEGER       NOT NULL,
    max_per_customer    INTEGER       NOT NULL,
    sales_starts_at     TIMESTAMPTZ   NOT NULL,
    sales_ends_at       TIMESTAMPTZ   NOT NULL,
    active              BOOLEAN       NOT NULL DEFAULT TRUE,
    created_at          TIMESTAMPTZ   NOT NULL,
    updated_at          TIMESTAMPTZ   NOT NULL,
    version             BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT uq_ticket_categories_event_name UNIQUE (event_id, name),
    CONSTRAINT ck_tc_price         CHECK (price >= 0),
    CONSTRAINT ck_tc_total         CHECK (total_quantity > 0),
    -- last line of defence against overselling: inventory can never go negative or exceed total
    CONSTRAINT ck_tc_remaining     CHECK (remaining_quantity >= 0 AND remaining_quantity <= total_quantity),
    CONSTRAINT ck_tc_max_per_cust  CHECK (max_per_customer > 0),
    CONSTRAINT ck_tc_sales_window  CHECK (sales_ends_at > sales_starts_at)
);
CREATE INDEX ix_ticket_categories_event ON ticket_categories (event_id);

-- ---------- Bookings & payments -------------------------------------
CREATE TABLE bookings (
    id             UUID PRIMARY KEY,
    reference      VARCHAR(20)   NOT NULL UNIQUE,
    customer_id    UUID          NOT NULL REFERENCES users (id),
    event_id       UUID          NOT NULL REFERENCES events (id),
    status         VARCHAR(20)   NOT NULL,
    total_amount   NUMERIC(12,2) NOT NULL,
    currency       VARCHAR(3)    NOT NULL,
    expires_at     TIMESTAMPTZ   NOT NULL,
    confirmed_at   TIMESTAMPTZ,
    cancelled_at   TIMESTAMPTZ,
    cancellation_reason VARCHAR(500),
    created_at     TIMESTAMPTZ   NOT NULL,
    updated_at     TIMESTAMPTZ   NOT NULL,
    version        BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT ck_bookings_status CHECK (status IN ('PENDING', 'CONFIRMED', 'CANCELLED', 'EXPIRED', 'REFUNDED')),
    CONSTRAINT ck_bookings_total  CHECK (total_amount >= 0)
);
CREATE INDEX ix_bookings_customer       ON bookings (customer_id, created_at DESC);
CREATE INDEX ix_bookings_event_status   ON bookings (event_id, status);
-- The expiry job scans only pending reservations
CREATE INDEX ix_bookings_pending_expiry ON bookings (expires_at) WHERE status = 'PENDING';

CREATE TABLE booking_items (
    id                  UUID PRIMARY KEY,
    booking_id          UUID          NOT NULL REFERENCES bookings (id) ON DELETE CASCADE,
    ticket_category_id  UUID          NOT NULL REFERENCES ticket_categories (id),
    quantity            INTEGER       NOT NULL,
    unit_price          NUMERIC(12,2) NOT NULL,
    line_total          NUMERIC(12,2) NOT NULL,
    CONSTRAINT uq_booking_items_category UNIQUE (booking_id, ticket_category_id),
    CONSTRAINT ck_booking_items_qty      CHECK (quantity > 0),
    CONSTRAINT ck_booking_items_amounts  CHECK (unit_price >= 0 AND line_total = unit_price * quantity)
);
CREATE INDEX ix_booking_items_category ON booking_items (ticket_category_id);

CREATE TABLE payments (
    id                 UUID PRIMARY KEY,
    booking_id         UUID          NOT NULL REFERENCES bookings (id),
    reference          VARCHAR(40)   NOT NULL UNIQUE,
    idempotency_key    VARCHAR(100)  NOT NULL UNIQUE,
    gateway_reference  VARCHAR(100),
    amount             NUMERIC(12,2) NOT NULL,
    currency           VARCHAR(3)    NOT NULL,
    status             VARCHAR(20)   NOT NULL,
    failure_reason     VARCHAR(255),
    processed_at       TIMESTAMPTZ,
    created_at         TIMESTAMPTZ   NOT NULL,
    updated_at         TIMESTAMPTZ   NOT NULL,
    version            BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT ck_payments_status CHECK (status IN ('PENDING', 'SUCCESS', 'FAILED', 'REFUNDED')),
    CONSTRAINT ck_payments_amount CHECK (amount >= 0)
);
CREATE INDEX ix_payments_booking ON payments (booking_id);
-- A booking can have at most one open payment and at most one captured payment
CREATE UNIQUE INDEX ux_payments_one_pending_per_booking ON payments (booking_id) WHERE status = 'PENDING';
CREATE UNIQUE INDEX ux_payments_one_success_per_booking ON payments (booking_id) WHERE status IN ('SUCCESS', 'REFUNDED');

-- ---------- Tickets & refunds ---------------------------------------
CREATE TABLE tickets (
    id                  UUID PRIMARY KEY,
    ticket_code         VARCHAR(20)  NOT NULL UNIQUE,
    booking_id          UUID         NOT NULL REFERENCES bookings (id),
    booking_item_id     UUID         NOT NULL REFERENCES booking_items (id),
    customer_id         UUID         NOT NULL REFERENCES users (id),
    event_id            UUID         NOT NULL REFERENCES events (id),
    ticket_category_id  UUID         NOT NULL REFERENCES ticket_categories (id),
    status              VARCHAR(20)  NOT NULL,
    issued_at           TIMESTAMPTZ  NOT NULL,
    checked_in_at       TIMESTAMPTZ,
    checked_in_by       UUID REFERENCES users (id),
    version             BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT ck_tickets_status  CHECK (status IN ('VALID', 'USED', 'CANCELLED', 'REFUNDED')),
    CONSTRAINT ck_tickets_checkin CHECK ((status = 'USED') = (checked_in_at IS NOT NULL))
);
CREATE INDEX ix_tickets_booking  ON tickets (booking_id);
CREATE INDEX ix_tickets_customer ON tickets (customer_id);
CREATE INDEX ix_tickets_event    ON tickets (event_id, status);

CREATE TABLE refunds (
    id             UUID PRIMARY KEY,
    payment_id     UUID          NOT NULL REFERENCES payments (id),
    booking_id     UUID          NOT NULL REFERENCES bookings (id),
    amount         NUMERIC(12,2) NOT NULL,
    reason         VARCHAR(500)  NOT NULL,
    status         VARCHAR(20)   NOT NULL,
    requested_by   UUID          NOT NULL REFERENCES users (id),
    decided_by     UUID REFERENCES users (id),
    decision_note  VARCHAR(500),
    requested_at   TIMESTAMPTZ   NOT NULL,
    decided_at     TIMESTAMPTZ,
    processed_at   TIMESTAMPTZ,
    version        BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT ck_refunds_status CHECK (status IN ('REQUESTED', 'APPROVED', 'REJECTED', 'PROCESSED')),
    CONSTRAINT ck_refunds_amount CHECK (amount >= 0)
);
CREATE INDEX ix_refunds_booking ON refunds (booking_id);
CREATE INDEX ix_refunds_status  ON refunds (status);
-- Only one live (non-rejected) refund per payment => refunds can never be duplicated
CREATE UNIQUE INDEX ux_refunds_one_active_per_payment ON refunds (payment_id) WHERE status <> 'REJECTED';

-- ---------- Notifications & audit -----------------------------------
CREATE TABLE notifications (
    id            UUID PRIMARY KEY,
    user_id       UUID          NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    type          VARCHAR(40)   NOT NULL,
    title         VARCHAR(200)  NOT NULL,
    message       VARCHAR(2000) NOT NULL,
    reference_id  UUID,
    status        VARCHAR(20)   NOT NULL DEFAULT 'PENDING',
    attempts      INTEGER       NOT NULL DEFAULT 0,
    read_at       TIMESTAMPTZ,
    sent_at       TIMESTAMPTZ,
    created_at    TIMESTAMPTZ   NOT NULL,
    CONSTRAINT ck_notifications_status CHECK (status IN ('PENDING', 'SENT', 'FAILED'))
);
CREATE INDEX ix_notifications_user    ON notifications (user_id, created_at DESC);
CREATE INDEX ix_notifications_pending ON notifications (created_at) WHERE status = 'PENDING';
-- Reminder job is idempotent: one reminder per user per event
CREATE UNIQUE INDEX ux_notifications_reminder ON notifications (user_id, reference_id) WHERE type = 'EVENT_REMINDER';

CREATE TABLE audit_logs (
    id           UUID PRIMARY KEY,
    actor_id     UUID,
    actor_email  VARCHAR(255),
    action       VARCHAR(60)  NOT NULL,
    entity_type  VARCHAR(60)  NOT NULL,
    entity_id    VARCHAR(64),
    metadata     JSONB,
    created_at   TIMESTAMPTZ  NOT NULL
);
CREATE INDEX ix_audit_logs_entity  ON audit_logs (entity_type, entity_id);
CREATE INDEX ix_audit_logs_created ON audit_logs (created_at DESC);
CREATE INDEX ix_audit_logs_actor   ON audit_logs (actor_id);
