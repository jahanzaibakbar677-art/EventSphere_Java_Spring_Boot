package com.eventsphere.security;

import com.eventsphere.entity.User;
import com.eventsphere.entity.enums.RoleName;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.Set;
import java.util.UUID;

/**
 * The authenticated caller. Built from the database on every request so that suspended accounts
 * and role changes take effect immediately, even while an access token is still unexpired.
 */
public final class AppUserPrincipal implements UserDetails {

    private final UUID id;
    private final String email;
    private final String fullName;
    private final transient String passwordHash;
    private final Set<RoleName> roles;
    private final boolean active;

    public AppUserPrincipal(UUID id, String email, String fullName, String passwordHash, Set<RoleName> roles, boolean active) {
        this.id = id;
        this.email = email;
        this.fullName = fullName;
        this.passwordHash = passwordHash;
        this.roles = Set.copyOf(roles);
        this.active = active;
    }

    public static AppUserPrincipal from(User user) {
        return new AppUserPrincipal(user.getId(), user.getEmail(), user.getFullName(), user.getPasswordHash(),
                user.roleNames(), user.isActive());
    }

    public UUID getId() {
        return id;
    }

    public String getFullName() {
        return fullName;
    }

    public Set<RoleName> getRoles() {
        return roles;
    }

    public boolean hasRole(RoleName role) {
        return roles.contains(role);
    }

    public boolean isAdmin() {
        return roles.contains(RoleName.ADMIN);
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return roles.stream().map(r -> new SimpleGrantedAuthority("ROLE_" + r.name())).toList();
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public boolean isEnabled() {
        return active;
    }

    @Override
    public boolean isAccountNonLocked() {
        return active;
    }
}
