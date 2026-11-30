package com.eventsphere.service;

import com.eventsphere.dto.common.PageResponse;
import com.eventsphere.dto.organizer.OrganizerRequest;
import com.eventsphere.dto.organizer.OrganizerResponse;
import com.eventsphere.entity.Organizer;
import com.eventsphere.entity.User;
import com.eventsphere.entity.enums.NotificationType;
import com.eventsphere.entity.enums.RoleName;
import com.eventsphere.entity.enums.VerificationStatus;
import com.eventsphere.exception.ConflictException;
import com.eventsphere.exception.ForbiddenException;
import com.eventsphere.exception.NotFoundException;
import com.eventsphere.mapper.OrganizerMapper;
import com.eventsphere.notification.NotificationPublisher;
import com.eventsphere.repository.OrganizerRepository;
import com.eventsphere.repository.RoleRepository;
import com.eventsphere.repository.UserRepository;
import com.eventsphere.security.AppUserPrincipal;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.UUID;

/**
 * Organizer lifecycle: a customer applies, an administrator verifies (granting the ORGANIZER role) or
 * rejects, and can later suspend or re-activate the organizer.
 */
@Service
public class OrganizerService {

    private final OrganizerRepository organizerRepository;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final AuditService auditService;
    private final NotificationPublisher notifications;
    private final Clock clock;

    public OrganizerService(OrganizerRepository organizerRepository, UserRepository userRepository,
                            RoleRepository roleRepository, AuditService auditService,
                            NotificationPublisher notifications, Clock clock) {
        this.organizerRepository = organizerRepository;
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.auditService = auditService;
        this.notifications = notifications;
        this.clock = clock;
    }

    @Transactional
    public OrganizerResponse apply(AppUserPrincipal actor, OrganizerRequest request) {
        if (organizerRepository.existsByUser_Id(actor.getId())) {
            throw new ConflictException("ORGANIZER_PROFILE_EXISTS", "You already have an organizer profile.");
        }
        User user = userRepository.findById(actor.getId()).orElseThrow(() -> new NotFoundException("User", actor.getId()));
        Organizer organizer = new Organizer(user, request.businessName().trim(), request.businessEmail().trim());
        apply(organizer, request);
        organizerRepository.save(organizer);
        auditService.record(AuditActions.ORGANIZER_APPLIED, "Organizer", organizer.getId(),
                "businessName", organizer.getBusinessName());
        return OrganizerMapper.toResponse(organizer);
    }

    @Transactional(readOnly = true)
    public OrganizerResponse getMine(AppUserPrincipal actor) {
        return organizerRepository.findByUser_Id(actor.getId()).map(OrganizerMapper::toResponse)
                .orElseThrow(() -> new NotFoundException("You do not have an organizer profile."));
    }

    /** Verified organizers are visible to any authenticated user; other states only to the owner or admins. */
    @Transactional(readOnly = true)
    public OrganizerResponse get(UUID organizerId, AppUserPrincipal actor) {
        Organizer organizer = load(organizerId);
        boolean owner = organizer.getUser().getId().equals(actor.getId());
        if (!actor.isAdmin() && !owner && organizer.getVerificationStatus() != VerificationStatus.VERIFIED) {
            throw new NotFoundException("Organizer", organizerId);
        }
        return OrganizerMapper.toResponse(organizer);
    }

    @Transactional(readOnly = true)
    public PageResponse<OrganizerResponse> list(VerificationStatus status, Pageable pageable) {
        var page = status != null
                ? organizerRepository.findByVerificationStatus(status, pageable)
                : organizerRepository.findAllBy(pageable);
        return PageResponse.of(page, OrganizerMapper::toResponse);
    }

    @Transactional
    public OrganizerResponse update(UUID organizerId, AppUserPrincipal actor, OrganizerRequest request) {
        Organizer organizer = load(organizerId);
        if (!actor.isAdmin() && !organizer.getUser().getId().equals(actor.getId())) {
            throw new ForbiddenException("You can only update your own organizer profile.");
        }
        organizer.setBusinessName(request.businessName().trim());
        organizer.setBusinessEmail(request.businessEmail().trim());
        apply(organizer, request);
        auditService.record(AuditActions.ORGANIZER_UPDATED, "Organizer", organizerId);
        return OrganizerMapper.toResponse(organizer);
    }

    @Transactional
    public OrganizerResponse decide(UUID organizerId, boolean approve, String note) {
        Organizer organizer = load(organizerId);
        if (organizer.getVerificationStatus() == VerificationStatus.VERIFIED && approve) {
            throw new ConflictException("ORGANIZER_ALREADY_VERIFIED", "Organizer is already verified.");
        }
        User user = organizer.getUser();
        if (approve) {
            organizer.setVerificationStatus(VerificationStatus.VERIFIED);
            organizer.setVerifiedAt(clock.instant());
            roleRepository.findByName(RoleName.ORGANIZER).ifPresent(role -> user.getRoles().add(role));
            auditService.record(AuditActions.ORGANIZER_VERIFIED, "Organizer", organizerId, "note", note);
        } else {
            organizer.setVerificationStatus(VerificationStatus.REJECTED);
            user.getRoles().removeIf(r -> r.getName() == RoleName.ORGANIZER);
            auditService.record(AuditActions.ORGANIZER_REJECTED, "Organizer", organizerId, "note", note);
        }
        notifications.publish(user.getId(), NotificationType.ORGANIZER_STATUS, "Organizer application update",
                "Your organizer application for " + organizer.getBusinessName() + " was "
                        + (approve ? "approved." : "rejected.") + (note != null ? " Note: " + note : ""),
                organizerId);
        return OrganizerMapper.toResponse(organizer);
    }

    @Transactional
    public OrganizerResponse setActive(UUID organizerId, boolean active) {
        Organizer organizer = load(organizerId);
        organizer.setActive(active);
        auditService.record(AuditActions.ORGANIZER_STATUS_CHANGED, "Organizer", organizerId, "active", active);
        notifications.publish(organizer.getUser().getId(), NotificationType.ORGANIZER_STATUS,
                "Organizer account " + (active ? "activated" : "suspended"),
                "Your organizer account " + organizer.getBusinessName() + " has been "
                        + (active ? "activated." : "suspended."), organizerId);
        return OrganizerMapper.toResponse(organizer);
    }

    private void apply(Organizer organizer, OrganizerRequest request) {
        organizer.setBusinessPhone(request.businessPhone());
        organizer.setWebsite(request.website());
        organizer.setDescription(request.description());
    }

    private Organizer load(UUID organizerId) {
        return organizerRepository.findById(organizerId)
                .orElseThrow(() -> new NotFoundException("Organizer", organizerId));
    }
}
