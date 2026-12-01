package com.tracebox.inventory.security;

import com.tracebox.inventory.user.User;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;

/** Adapts the User entity (role already initialised) to Spring Security. */
public class UserPrincipal implements UserDetails {

    private final User user;

    private UserPrincipal(User user) {
        this.user = user;
    }

    public static UserPrincipal of(User user) {
        return new UserPrincipal(user);
    }

    public Long getId() { return user.getId(); }
    public User getUser() { return user; }
    public String getRoleName() { return user.getRole().getRoleName().name(); }

    /** ADMIN -> ROLE_ADMIN, USER -> ROLE_USER (used with hasRole(...)). */
    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + getRoleName()));
    }

    @Override public String getPassword() { return user.getPassword(); }
    @Override public String getUsername() { return user.getEmail(); }
    @Override public boolean isAccountNonExpired() { return true; }
    @Override public boolean isAccountNonLocked() { return true; }
    @Override public boolean isCredentialsNonExpired() { return true; }

    /** Deactivated accounts cannot log in and their existing tokens stop working immediately. */
    @Override public boolean isEnabled() { return user.isActive(); }
}
