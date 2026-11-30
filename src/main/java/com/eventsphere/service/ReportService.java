package com.eventsphere.service;

import com.eventsphere.dto.report.AdminReportResponse;
import com.eventsphere.dto.report.BookingCounts;
import com.eventsphere.dto.report.EventReportResponse;
import com.eventsphere.dto.report.EventRevenue;
import com.eventsphere.dto.report.OrganizerReportResponse;
import com.eventsphere.entity.Event;
import com.eventsphere.exception.ForbiddenException;
import com.eventsphere.exception.NotFoundException;
import com.eventsphere.repository.EventRepository;
import com.eventsphere.security.AppUserPrincipal;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Reporting with SQL aggregation in PostgreSQL (COUNT ... FILTER, SUM, GROUP BY). No report loads
 * individual bookings or tickets into application memory.
 */
@Service
public class ReportService {

    private static final String BOOKING_COUNTS = """
            count(*) AS total,
            count(*) FILTER (WHERE b.status = 'PENDING')   AS pending,
            count(*) FILTER (WHERE b.status = 'CONFIRMED') AS confirmed,
            count(*) FILTER (WHERE b.status = 'CANCELLED') AS cancelled,
            count(*) FILTER (WHERE b.status = 'EXPIRED')   AS expired,
            count(*) FILTER (WHERE b.status = 'REFUNDED')  AS refunded
            """;

    private final NamedParameterJdbcTemplate jdbc;
    private final EventRepository eventRepository;
    private final EventAccessPolicy accessPolicy;
    private final Clock clock;

    public ReportService(NamedParameterJdbcTemplate jdbc, EventRepository eventRepository,
                         EventAccessPolicy accessPolicy, Clock clock) {
        this.jdbc = jdbc;
        this.eventRepository = eventRepository;
        this.accessPolicy = accessPolicy;
        this.clock = clock;
    }

    /** Organizers get their own report; admins may pass any organizer id. */
    @Transactional(readOnly = true)
    public OrganizerReportResponse organizerReport(AppUserPrincipal actor, UUID requestedOrganizerId) {
        UUID organizerId;
        if (actor.isAdmin() && requestedOrganizerId != null) {
            organizerId = requestedOrganizerId;
        } else {
            organizerId = accessPolicy.organizerIdOf(actor)
                    .orElseThrow(() -> new ForbiddenException("An organizer profile is required."));
            if (requestedOrganizerId != null && !requestedOrganizerId.equals(organizerId)) {
                throw new ForbiddenException("Organizers can only view their own reports.");
            }
        }
        var p = new MapSqlParameterSource("org", organizerId);

        Map<String, Object> events = jdbc.queryForMap("""
                SELECT count(*) AS total,
                       count(*) FILTER (WHERE publication_status = 'PUBLISHED') AS published,
                       count(*) FILTER (WHERE status = 'CANCELLED') AS cancelled
                FROM events WHERE organizer_id = :org
                """, p);
        BookingCounts bookings = bookingCounts("JOIN events e ON e.id = b.event_id WHERE e.organizer_id = :org", p);
        Map<String, Object> tickets = jdbc.queryForMap("""
                SELECT count(*) FILTER (WHERE t.status IN ('VALID', 'USED')) AS sold,
                       count(*) FILTER (WHERE t.status = 'USED') AS checked_in
                FROM tickets t JOIN events e ON e.id = t.event_id WHERE e.organizer_id = :org
                """, p);
        long remaining = jdbc.queryForObject("""
                SELECT coalesce(sum(tc.remaining_quantity), 0) FROM ticket_categories tc
                JOIN events e ON e.id = tc.event_id
                WHERE e.organizer_id = :org AND e.status = 'SCHEDULED' AND tc.active
                """, p, Long.class);
        BigDecimal gross = money("""
                SELECT coalesce(sum(pay.amount), 0) FROM payments pay
                JOIN bookings b ON b.id = pay.booking_id JOIN events e ON e.id = b.event_id
                WHERE e.organizer_id = :org AND pay.status IN ('SUCCESS', 'REFUNDED')
                """, p);
        BigDecimal refunded = money("""
                SELECT coalesce(sum(r.amount), 0) FROM refunds r
                JOIN bookings b ON b.id = r.booking_id JOIN events e ON e.id = b.event_id
                WHERE e.organizer_id = :org AND r.status = 'PROCESSED'
                """, p);
        List<EventRevenue> byEvent = jdbc.query("""
                SELECT e.id, e.title,
                       (SELECT count(*) FROM tickets t WHERE t.event_id = e.id AND t.status IN ('VALID', 'USED')) AS sold,
                       (SELECT coalesce(sum(pay.amount), 0) FROM payments pay JOIN bookings b ON b.id = pay.booking_id
                         WHERE b.event_id = e.id AND pay.status = 'SUCCESS') AS revenue
                FROM events e WHERE e.organizer_id = :org
                ORDER BY revenue DESC, e.starts_at
                LIMIT 50
                """, p, (rs, i) -> new EventRevenue(rs.getObject("id", UUID.class), rs.getString("title"),
                rs.getLong("sold"), rs.getBigDecimal("revenue")));

        return new OrganizerReportResponse(organizerId, num(events, "total"), num(events, "published"),
                num(events, "cancelled"), bookings, num(tickets, "sold"), remaining, num(tickets, "checked_in"),
                gross, refunded, gross.subtract(refunded), byEvent);
    }

    @Transactional(readOnly = true)
    public EventReportResponse eventReport(UUID eventId, AppUserPrincipal actor) {
        Event event = eventRepository.findById(eventId).orElseThrow(() -> new NotFoundException("Event", eventId));
        accessPolicy.requireCanManage(event, actor);
        var p = new MapSqlParameterSource("event", eventId);

        BookingCounts bookings = bookingCounts("WHERE b.event_id = :event", p);
        Map<String, Object> tickets = jdbc.queryForMap("""
                SELECT count(*) FILTER (WHERE status IN ('VALID', 'USED')) AS sold,
                       count(*) FILTER (WHERE status = 'USED') AS attended
                FROM tickets WHERE event_id = :event
                """, p);
        long remaining = jdbc.queryForObject("""
                SELECT coalesce(sum(remaining_quantity), 0) FROM ticket_categories WHERE event_id = :event AND active
                """, p, Long.class);
        BigDecimal gross = money("""
                SELECT coalesce(sum(pay.amount), 0) FROM payments pay JOIN bookings b ON b.id = pay.booking_id
                WHERE b.event_id = :event AND pay.status IN ('SUCCESS', 'REFUNDED')
                """, p);
        BigDecimal refunded = money("""
                SELECT coalesce(sum(r.amount), 0) FROM refunds r JOIN bookings b ON b.id = r.booking_id
                WHERE b.event_id = :event AND r.status = 'PROCESSED'
                """, p);
        List<EventReportResponse.CategoryBreakdown> categories = jdbc.query("""
                SELECT tc.id, tc.name, tc.price, tc.total_quantity, tc.remaining_quantity,
                       (SELECT count(*) FROM tickets t WHERE t.ticket_category_id = tc.id AND t.status IN ('VALID', 'USED')) AS sold,
                       (SELECT coalesce(sum(bi.line_total), 0) FROM booking_items bi JOIN bookings b ON b.id = bi.booking_id
                         WHERE bi.ticket_category_id = tc.id AND b.status = 'CONFIRMED') AS revenue
                FROM ticket_categories tc WHERE tc.event_id = :event ORDER BY tc.price
                """, p, (rs, i) -> new EventReportResponse.CategoryBreakdown(rs.getObject("id", UUID.class),
                rs.getString("name"), rs.getBigDecimal("price"), rs.getInt("total_quantity"),
                rs.getInt("remaining_quantity"), rs.getLong("sold"), rs.getBigDecimal("revenue")));

        long sold = num(tickets, "sold");
        long attended = num(tickets, "attended");
        double rate = sold == 0 ? 0.0 : Math.round(attended * 10000.0 / sold) / 100.0;
        return new EventReportResponse(eventId, event.getTitle(), event.getCapacity(), bookings, sold, remaining,
                attended, rate, gross, refunded, categories);
    }

    @Transactional(readOnly = true)
    public AdminReportResponse adminReport() {
        var none = new MapSqlParameterSource();
        Map<String, Object> totals = jdbc.queryForMap("""
                SELECT (SELECT count(*) FROM users) AS users,
                       (SELECT count(*) FROM organizers) AS organizers,
                       (SELECT count(*) FROM organizers WHERE verification_status = 'PENDING') AS pending_organizers,
                       (SELECT count(*) FROM events) AS events,
                       (SELECT count(*) FROM events WHERE publication_status = 'PUBLISHED' AND status = 'SCHEDULED') AS published,
                       (SELECT count(*) FROM tickets WHERE status IN ('VALID', 'USED')) AS tickets_sold,
                       (SELECT coalesce(sum(amount), 0) FROM payments WHERE status IN ('SUCCESS', 'REFUNDED')) AS gross
                """, none);
        BookingCounts bookings = bookingCounts("", none);
        Map<String, Object> refunds = jdbc.queryForMap("""
                SELECT count(*) FILTER (WHERE status = 'REQUESTED') AS requested,
                       count(*) FILTER (WHERE status = 'APPROVED')  AS approved,
                       count(*) FILTER (WHERE status = 'REJECTED')  AS rejected,
                       count(*) FILTER (WHERE status = 'PROCESSED') AS processed,
                       coalesce(sum(amount) FILTER (WHERE status = 'PROCESSED'), 0) AS processed_amount
                FROM refunds
                """, none);
        List<EventRevenue> popular = jdbc.query("""
                SELECT e.id, e.title, count(t.id) AS sold,
                       (SELECT coalesce(sum(pay.amount), 0) FROM payments pay JOIN bookings b ON b.id = pay.booking_id
                         WHERE b.event_id = e.id AND pay.status = 'SUCCESS') AS revenue
                FROM events e LEFT JOIN tickets t ON t.event_id = e.id AND t.status IN ('VALID', 'USED')
                GROUP BY e.id, e.title
                ORDER BY sold DESC, e.title
                LIMIT 5
                """, none, (rs, i) -> new EventRevenue(rs.getObject("id", UUID.class), rs.getString("title"),
                rs.getLong("sold"), rs.getBigDecimal("revenue")));
        var since = new MapSqlParameterSource("since",
                Timestamp.from(clock.instant().truncatedTo(ChronoUnit.DAYS).minus(365, ChronoUnit.DAYS)));
        List<AdminReportResponse.MonthlyBookings> monthly = jdbc.query("""
                SELECT to_char(date_trunc('month', b.created_at AT TIME ZONE 'UTC'), 'YYYY-MM') AS month,
                       count(*) AS bookings,
                       count(*) FILTER (WHERE b.status = 'CONFIRMED') AS confirmed,
                       coalesce(sum(b.total_amount) FILTER (WHERE b.status = 'CONFIRMED'), 0) AS revenue
                FROM bookings b WHERE b.created_at >= :since
                GROUP BY 1 ORDER BY 1
                """, since, (rs, i) -> new AdminReportResponse.MonthlyBookings(rs.getString("month"),
                rs.getLong("bookings"), rs.getLong("confirmed"), rs.getBigDecimal("revenue")));

        return new AdminReportResponse(num(totals, "users"), num(totals, "organizers"),
                num(totals, "pending_organizers"), num(totals, "events"), num(totals, "published"), bookings,
                num(totals, "tickets_sold"), (BigDecimal) totals.get("gross"),
                new AdminReportResponse.RefundSummary(num(refunds, "requested"), num(refunds, "approved"),
                        num(refunds, "rejected"), num(refunds, "processed"), (BigDecimal) refunds.get("processed_amount")),
                popular, monthly);
    }

    private BookingCounts bookingCounts(String fromClause, MapSqlParameterSource params) {
        Map<String, Object> row = jdbc.queryForMap("SELECT " + BOOKING_COUNTS + " FROM bookings b " + fromClause, params);
        return new BookingCounts(num(row, "total"), num(row, "pending"), num(row, "confirmed"), num(row, "cancelled"),
                num(row, "expired"), num(row, "refunded"));
    }

    private BigDecimal money(String sql, MapSqlParameterSource params) {
        BigDecimal value = jdbc.queryForObject(sql, params, BigDecimal.class);
        return value != null ? value : BigDecimal.ZERO;
    }

    private static long num(Map<String, Object> row, String key) {
        Object value = row.get(key);
        return value instanceof Number n ? n.longValue() : 0L;
    }
}
