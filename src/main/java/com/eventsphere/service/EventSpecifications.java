package com.eventsphere.service;

import com.eventsphere.dto.event.EventSearchCriteria;
import com.eventsphere.entity.Event;
import com.eventsphere.entity.enums.EventStatus;
import com.eventsphere.entity.enums.PublicationStatus;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import java.util.Locale;
import java.util.UUID;

/** Builds dynamic, index-friendly JPA criteria for event discovery and management listings. */
public final class EventSpecifications {

    private EventSpecifications() {
    }

    /** Public discovery: only published, scheduled events are ever returned. */
    public static Specification<Event> publicDiscovery(EventSearchCriteria c) {
        return common(c)
                .and((r, q, cb) -> cb.equal(r.get("publicationStatus"), PublicationStatus.PUBLISHED))
                .and((r, q, cb) -> cb.equal(r.get("status"), EventStatus.SCHEDULED));
    }

    /** Management listing, optionally restricted to one organizer. */
    public static Specification<Event> management(EventSearchCriteria c, UUID forcedOrganizerId) {
        Specification<Event> spec = common(c);
        UUID organizerId = forcedOrganizerId != null ? forcedOrganizerId : c.organizerId();
        if (organizerId != null) {
            spec = spec.and((r, q, cb) -> cb.equal(r.get("organizer").get("id"), organizerId));
        }
        if (c.publicationStatus() != null) {
            spec = spec.and((r, q, cb) -> cb.equal(r.get("publicationStatus"), c.publicationStatus()));
        }
        if (c.status() != null) {
            spec = spec.and((r, q, cb) -> cb.equal(r.get("status"), c.status()));
        }
        return spec;
    }

    private static Specification<Event> common(EventSearchCriteria c) {
        Specification<Event> spec = (r, q, cb) -> cb.conjunction();
        if (c == null) {
            return spec;
        }
        if (c.q() != null && !c.q().isBlank()) {
            String like = "%" + escape(c.q().trim().toLowerCase(Locale.ROOT)) + "%";
            spec = spec.and((r, q, cb) -> cb.like(cb.lower(r.get("title")), like, '\\'));
        }
        if (c.category() != null && !c.category().isBlank()) {
            String code = c.category().trim().toUpperCase(Locale.ROOT);
            spec = spec.and((r, q, cb) -> cb.equal(r.get("category").get("code"), code));
        }
        if (c.city() != null && !c.city().isBlank()) {
            String city = c.city().trim().toLowerCase(Locale.ROOT);
            spec = spec.and((r, q, cb) -> cb.equal(cb.lower(r.get("venue").get("city")), city));
        }
        if (c.from() != null) {
            spec = spec.and((r, q, cb) -> cb.greaterThanOrEqualTo(r.get("startsAt"), c.from()));
        }
        if (c.to() != null) {
            spec = spec.and((r, q, cb) -> cb.lessThanOrEqualTo(r.get("startsAt"), c.to()));
        }
        if (c.minPrice() != null) {
            spec = spec.and((r, q, cb) -> cb.greaterThanOrEqualTo(r.get("minPrice"), c.minPrice()));
        }
        if (c.maxPrice() != null) {
            spec = spec.and((r, q, cb) -> cb.lessThanOrEqualTo(r.get("minPrice"), c.maxPrice()));
        }
        if (c.organizerId() != null) {
            spec = spec.and((r, q, cb) -> cb.equal(r.get("organizer").get("id"), c.organizerId()));
        }
        return spec;
    }

    /** Whitelisted sort keys; unknown values fall back to soonest-first. */
    public static Sort sort(String key) {
        if (key == null) {
            return Sort.by(Sort.Order.asc("startsAt"));
        }
        return switch (key) {
            case "-date" -> Sort.by(Sort.Order.desc("startsAt"));
            case "price" -> Sort.by(Sort.Order.asc("minPrice").nullsLast(), Sort.Order.asc("startsAt"));
            case "-price" -> Sort.by(Sort.Order.desc("minPrice").nullsLast(), Sort.Order.asc("startsAt"));
            case "title" -> Sort.by(Sort.Order.asc("title"));
            case "-title" -> Sort.by(Sort.Order.desc("title"));
            case "-created" -> Sort.by(Sort.Order.desc("createdAt"));
            default -> Sort.by(Sort.Order.asc("startsAt"));
        };
    }

    private static String escape(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
