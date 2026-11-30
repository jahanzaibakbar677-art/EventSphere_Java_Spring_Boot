package com.eventsphere.service;

import com.eventsphere.dto.auth.AuthResponse;
import com.eventsphere.dto.auth.LoginRequest;
import com.eventsphere.dto.auth.RegisterRequest;
import com.eventsphere.dto.user.UserResponse;
import com.eventsphere.entity.Role;
import com.eventsphere.entity.User;
import com.eventsphere.entity.enums.NotificationType;
import com.eventsphere.entity.enums.RoleName;
import com.eventsphere.exception.ConflictException;
import com.eventsphere.exception.NotFoundException;
import com.eventsphere.exception.UnauthorizedException;
import com.eventsphere.mapper.UserMapper;
import com.eventsphere.notification.NotificationPublisher;
import com.eventsphere.repository.RoleRepository;
import com.eventsphere.repository.UserRepository;
import com.eventsphere.security.AppUserPrincipal;
import com.eventsphere.security.JwtService;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.UUID;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final AuditService auditService;
    private final NotificationPublisher notifications;

    public AuthService(UserRepository userRepository, RoleRepository roleRepository, PasswordEncoder passwordEncoder,
                       AuthenticationManager authenticationManager, JwtService jwtService,
                       RefreshTokenService refreshTokenService, AuditService auditService,
                       NotificationPublisher notifications) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
        this.auditService = auditService;
        this.notifications = notifications;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = normalise(request.email());
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new ConflictException("EMAIL_ALREADY_REGISTERED", "An account with this email already exists.");
        }
        Role customer = roleRepository.findByName(RoleName.CUSTOMER)
                .orElseThrow(() -> new IllegalStateException("CUSTOMER role missing"));
        User user = new User(email, passwordEncoder.encode(request.password()), request.fullName().trim(), request.phone());
        user.getRoles().add(customer);
        userRepository.save(user);

        auditService.recordAs(user.getId(), email, AuditActions.USER_REGISTERED, "User", user.getId());
        notifications.publish(user.getId(), NotificationType.REGISTRATION, "Welcome to EventSphere",
                "Hi " + user.getFullName() + ", your account has been created.", user.getId());
        return issueTokens(user);
    }

    /**
     * Not wrapped in one transaction: the failed-login audit entry must be committed even though the
     * request fails. Each step (audit, refresh-token issue) runs in its own short transaction.
     */
    public AuthResponse login(LoginRequest request) {
        String email = normalise(request.email());
        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(email, request.password()));
        } catch (BadCredentialsException e) {
            auditService.recordAs(null, email, AuditActions.LOGIN_FAILED, "User", null);
            // same message for unknown e-mail and wrong password to avoid account enumeration
            throw new UnauthorizedException("INVALID_CREDENTIALS", "Invalid email or password.");
        }
        AppUserPrincipal principal = (AppUserPrincipal) authentication.getPrincipal();
        User user = userRepository.findById(principal.getId()).orElseThrow();
        auditService.recordAs(user.getId(), user.getEmail(), AuditActions.LOGIN_SUCCEEDED, "User", user.getId());
        return issueTokens(user);
    }

    /** Not transactional on purpose: rotation commits its own transaction, including reuse revocation. */
    public AuthResponse refresh(String refreshToken) {
        RefreshTokenService.IssuedRefreshToken rotated = refreshTokenService.rotate(refreshToken);
        User user = rotated.user();
        JwtService.IssuedToken access = jwtService.generateAccessToken(AppUserPrincipal.from(user));
        return new AuthResponse("Bearer", access.value(), access.expiresAt(), rotated.rawToken(),
                rotated.expiresAt(), UserMapper.toResponse(user));
    }

    @Transactional
    public void logout(String refreshToken, AppUserPrincipal actor) {
        refreshTokenService.revoke(refreshToken, actor.getId());
        auditService.record(AuditActions.LOGOUT, "User", actor.getId());
    }

    @Transactional(readOnly = true)
    public UserResponse me(UUID userId) {
        return userRepository.findById(userId).map(UserMapper::toResponse)
                .orElseThrow(() -> new NotFoundException("User", userId));
    }

    private AuthResponse issueTokens(User user) {
        JwtService.IssuedToken access = jwtService.generateAccessToken(AppUserPrincipal.from(user));
        RefreshTokenService.IssuedRefreshToken refresh = refreshTokenService.issue(user);
        return new AuthResponse("Bearer", access.value(), access.expiresAt(), refresh.rawToken(),
                refresh.expiresAt(), UserMapper.toResponse(user));
    }

    private static String normalise(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
