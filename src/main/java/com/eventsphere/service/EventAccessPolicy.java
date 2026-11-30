package com.eventsphere.service;

import com.eventsphere.entity.Event;
import com.eventsphere.entity.Organizer;
import com.eventsphere.entity.enums.RoleName;
import com.eventsphere.exception.ForbiddenException;
import com.eventsphere.repository.OrganizerRepository;
import com.eventsphere.security.AppUserPrincipal;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

/**
 * Central ownership rule: administrators may manage every event, organizers only their own.
 * Every management operation on events, ticket categories, attendees and reports goes through here.
 */
@Component
public class EventAccessPolicy {

    private final OrganizerRepository organizerRepository;

    public EventAccessPolicy(OrganizerRepository organizerRepository) {
        this.organizerRepository = organizerRepository;
    }

    public boolean canManage(Event event, AppUserPrincipal actor) {
        if (actor == null) {
            return false;
        }
        if (actor.isAdmin()) {
            return true;
        }
        return actor.hasRole(RoleName.ORGANIZER)
                && organizerIdOf(actor).map(event::isOwnedBy).orElse(false);
    }

    public void requireCanManage(Event event, AppUserPrincipal actor) {
        if (!canManage(event, actor)) {
            throw new ForbiddenException("You can only manage events that belong to your organization.");
        }
    }

    /** The organizer profile of the caller, which must be verified and active to run events. */
    public Organizer requireActiveOrganizer(AppUserPrincipal actor) {
        Organizer organizer = organizerRepository.findByUser_Id(actor.getId())
                .orElseThrow(() -> new ForbiddenException("An organizer profile is required."));
        if (!organizer.canManageEvents()) {
            throw new ForbiddenException("Your organizer account is not verified or is suspended.");
        }
        return organizer;
    }

    public Optional<UUID> organizerIdOf(AppUserPrincipal actor) {
        return organizerRepository.findByUser_Id(actor.getId()).map(Organizer::getId);
    }
}
