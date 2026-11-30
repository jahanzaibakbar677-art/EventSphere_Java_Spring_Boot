package com.eventsphere.service;

/** Canonical audit action names (stable values, used for filtering). */
public final class AuditActions {

    public static final String USER_REGISTERED = "USER_REGISTERED";
    public static final String LOGIN_SUCCEEDED = "LOGIN_SUCCEEDED";
    public static final String LOGIN_FAILED = "LOGIN_FAILED";
    public static final String LOGOUT = "LOGOUT";
    public static final String REFRESH_TOKEN_REUSE_DETECTED = "REFRESH_TOKEN_REUSE_DETECTED";
    public static final String PASSWORD_CHANGED = "PASSWORD_CHANGED";
    public static final String PROFILE_UPDATED = "PROFILE_UPDATED";
    public static final String USER_STATUS_CHANGED = "USER_STATUS_CHANGED";
    public static final String USER_ROLES_CHANGED = "USER_ROLES_CHANGED";
    public static final String ORGANIZER_APPLIED = "ORGANIZER_APPLIED";
    public static final String ORGANIZER_UPDATED = "ORGANIZER_UPDATED";
    public static final String ORGANIZER_VERIFIED = "ORGANIZER_VERIFIED";
    public static final String ORGANIZER_REJECTED = "ORGANIZER_REJECTED";
    public static final String ORGANIZER_STATUS_CHANGED = "ORGANIZER_STATUS_CHANGED";
    public static final String VENUE_CREATED = "VENUE_CREATED";
    public static final String VENUE_UPDATED = "VENUE_UPDATED";
    public static final String VENUE_DEACTIVATED = "VENUE_DEACTIVATED";
    public static final String EVENT_CREATED = "EVENT_CREATED";
    public static final String EVENT_UPDATED = "EVENT_UPDATED";
    public static final String EVENT_PUBLISHED = "EVENT_PUBLISHED";
    public static final String EVENT_UNPUBLISHED = "EVENT_UNPUBLISHED";
    public static final String EVENT_CANCELLED = "EVENT_CANCELLED";
    public static final String TICKET_CATEGORY_CREATED = "TICKET_CATEGORY_CREATED";
    public static final String TICKET_CATEGORY_UPDATED = "TICKET_CATEGORY_UPDATED";
    public static final String TICKET_CATEGORY_DEACTIVATED = "TICKET_CATEGORY_DEACTIVATED";
    public static final String BOOKING_CREATED = "BOOKING_CREATED";
    public static final String BOOKING_CANCELLED = "BOOKING_CANCELLED";
    public static final String BOOKING_EXPIRED = "BOOKING_EXPIRED";
    public static final String BOOKING_CONFIRMED = "BOOKING_CONFIRMED";
    public static final String PAYMENT_INITIATED = "PAYMENT_INITIATED";
    public static final String PAYMENT_SUCCEEDED = "PAYMENT_SUCCEEDED";
    public static final String PAYMENT_FAILED = "PAYMENT_FAILED";
    public static final String TICKETS_ISSUED = "TICKETS_ISSUED";
    public static final String TICKET_VERIFIED = "TICKET_VERIFIED";
    public static final String TICKET_CHECKED_IN = "TICKET_CHECKED_IN";
    public static final String REFUND_REQUESTED = "REFUND_REQUESTED";
    public static final String REFUND_APPROVED = "REFUND_APPROVED";
    public static final String REFUND_REJECTED = "REFUND_REJECTED";
    public static final String REFUND_PROCESSED = "REFUND_PROCESSED";

    private AuditActions() {
    }
}
