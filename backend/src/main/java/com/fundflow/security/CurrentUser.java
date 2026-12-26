package com.fundflow.security;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

/** The logged-in user, kept in the server session. */
public class CurrentUser implements UserDetails, CredentialsContainer {

    private final UUID id;
    private final String email;
    private final Role role;
    private String passwordHash;

    public CurrentUser(AppUser user) {
        this.id = user.getId();
        this.email = user.getEmail();
        this.role = user.getRole();
        this.passwordHash = user.getPasswordHash();
    }

    public UUID id() {
        return id;
    }

    public Role role() {
        return role;
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    /** Spring calls this after login, so the hash does not stay in the session. */
    @Override
    public void eraseCredentials() {
        passwordHash = null;
    }
}
