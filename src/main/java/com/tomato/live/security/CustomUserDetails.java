package com.tomato.live.security;

import com.tomato.live.entity.Role;
import com.tomato.live.entity.User;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;

public class CustomUserDetails implements UserDetails {

    private final String userId;
    private final String username;
    private final String passwordHash;
    private final Role role;
    private final String actorId;

    public CustomUserDetails(User user) {
        this.userId = user.getId();
        this.username = user.getUsername();
        this.passwordHash = user.getPasswordHash();
        this.role = user.getRole();
        this.actorId = user.getActorId();
    }

    public CustomUserDetails(String userId, String username, Role role, String actorId) {
        this.userId = userId;
        this.username = username;
        this.passwordHash = "";
        this.role = role;
        this.actorId = actorId;
    }

    public String getUserId() { return userId; }
    public Role getRole() { return role; }
    public String getActorId() { return actorId; }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    @Override
    public String getPassword() { return passwordHash; }

    @Override
    public String getUsername() { return username; }

    @Override
    public boolean isAccountNonExpired() { return true; }

    @Override
    public boolean isAccountNonLocked() { return true; }

    @Override
    public boolean isCredentialsNonExpired() { return true; }

    @Override
    public boolean isEnabled() { return true; }
}
