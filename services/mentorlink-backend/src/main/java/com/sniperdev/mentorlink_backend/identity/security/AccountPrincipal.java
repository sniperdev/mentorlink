package com.sniperdev.mentorlink_backend.identity.security;

import com.sniperdev.mentorlink_backend.users.model.User;
import com.sniperdev.mentorlink_backend.users.model.UserRole;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.io.Serial;
import java.io.Serializable;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Getter
public class AccountPrincipal implements UserDetails, CredentialsContainer, Serializable {

    private final UUID id;
    private final String email;
    private String passwordHash;
    private final UserRole role;

    @Serial
    private static final long serialVersionUID = 1L;

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + this.role.name()));
    }

    @Override
    public @Nullable String getPassword() {
        return this.passwordHash;
    }

    @Override
    public String getUsername() {
        return this.id.toString();
    }

    @Override
    public void eraseCredentials() {
        this.passwordHash = null;
    }

    public static AccountPrincipal from(User user) {
        return new AccountPrincipal(user.getId(), user.getEmail(), user.getPasswordHash(), user.getRole());
    }
}
