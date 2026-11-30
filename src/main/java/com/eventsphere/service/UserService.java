package com.eventsphere.service;

import com.eventsphere.dto.common.PageResponse;
import com.eventsphere.dto.user.ChangePasswordRequest;
import com.eventsphere.dto.user.UpdateProfileRequest;
import com.eventsphere.dto.user.UserResponse;
import com.eventsphere.entity.Role;
import com.eventsphere.entity.User;
import com.eventsphere.entity.enums.RoleName;
import com.eventsphere.entity.enums.UserStatus;
import com.eventsphere.exception.BusinessRuleException;
import com.eventsphere.exception.NotFoundException;
import com.eventsphere.mapper.UserMapper;
import com.eventsphere.repository.RoleRepository;
import com.eventsphere.repository.UserRepository;
import com.eventsphere.security.AppUserPrincipal;
import jakarta.persistence.criteria.Join;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenService refreshTokenService;
    private final AuditService auditService;

    public UserService(UserRepository userRepository, RoleRepository roleRepository, PasswordEncoder passwordEncoder,
                       RefreshTokenService refreshTokenService, AuditService auditService) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.refreshTokenService = refreshTokenService;
        this.auditService = auditService;
    }

    @Transactional
    public UserResponse updateProfile(UUID userId, UpdateProfileRequest request) {
        User user = load(userId);
        user.setFullName(request.fullName().trim());
        user.setPhone(request.phone());
        auditService.record(AuditActions.PROFILE_UPDATED, "User", userId);
        return UserMapper.toResponse(user);
    }

    /** Changing the password signs the user out everywhere by revoking all refresh tokens. */
    @Transactional
    public void changePassword(UUID userId, ChangePasswordRequest request) {
        User user = load(userId);
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new BusinessRuleException("INVALID_CURRENT_PASSWORD", "Current password is incorrect.");
        }
        if (passwordEncoder.matches(request.newPassword(), user.getPasswordHash())) {
            throw new BusinessRuleException("PASSWORD_REUSED", "New password must differ from the current one.");
        }
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        refreshTokenService.revokeAll(userId);
        auditService.record(AuditActions.PASSWORD_CHANGED, "User", userId);
    }

    // ---------------------------------------------------------------- administration

    @Transactional(readOnly = true)
    public PageResponse<UserResponse> search(String q, UserStatus status, RoleName role, Pageable pageable) {
        Specification<User> spec = (root, query, cb) -> cb.conjunction();
        if (q != null && !q.isBlank()) {
            String like = "%" + q.trim().toLowerCase(Locale.ROOT).replace("%", "\\%").replace("_", "\\_") + "%";
            spec = spec.and((r, qu, cb) -> cb.or(cb.like(cb.lower(r.get("email")), like),
                    cb.like(cb.lower(r.get("fullName")), like)));
        }
        if (status != null) {
            spec = spec.and((r, qu, cb) -> cb.equal(r.get("status"), status));
        }
        if (role != null) {
            spec = spec.and((r, qu, cb) -> {
                qu.distinct(true);
                Join<User, Role> roles = r.join("roles");
                return cb.equal(roles.get("name"), role);
            });
        }
        return PageResponse.of(userRepository.findAll(spec, pageable), UserMapper::toResponse);
    }

    @Transactional(readOnly = true)
    public UserResponse get(UUID userId) {
        return UserMapper.toResponse(load(userId));
    }

    @Transactional
    public UserResponse updateStatus(UUID userId, UserStatus status, String reason, AppUserPrincipal admin) {
        if (userId.equals(admin.getId()) && status != UserStatus.ACTIVE) {
            throw new BusinessRuleException("CANNOT_DISABLE_SELF", "Administrators cannot suspend their own account.");
        }
        User user = load(userId);
        UserStatus previous = user.getStatus();
        user.setStatus(status);
        if (status != UserStatus.ACTIVE) {
            refreshTokenService.revokeAll(userId);
        }
        auditService.record(AuditActions.USER_STATUS_CHANGED, "User", userId,
                "from", previous, "to", status, "reason", reason);
        return UserMapper.toResponse(user);
    }

    @Transactional
    public UserResponse updateRoles(UUID userId, Set<RoleName> roles, AppUserPrincipal admin) {
        if (userId.equals(admin.getId()) && !roles.contains(RoleName.ADMIN)) {
            throw new BusinessRuleException("CANNOT_REMOVE_OWN_ADMIN", "Administrators cannot remove their own ADMIN role.");
        }
        User user = load(userId);
        Set<RoleName> previous = user.roleNames();
        Set<Role> newRoles = roles.stream()
                .map(r -> roleRepository.findByName(r).orElseThrow(() -> new IllegalStateException("Role missing: " + r)))
                .collect(Collectors.toSet());
        user.getRoles().clear();
        user.getRoles().addAll(newRoles);
        auditService.record(AuditActions.USER_ROLES_CHANGED, "User", userId, "from", previous, "to", roles);
        return UserMapper.toResponse(user);
    }

    private User load(UUID userId) {
        return userRepository.findById(userId).orElseThrow(() -> new NotFoundException("User", userId));
    }
}
