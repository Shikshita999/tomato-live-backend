package com.tomato.live.dto;

import com.tomato.live.entity.Role;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public class AuthDtos {

    public record RegisterRequest(
            @NotBlank @Size(min = 3, max = 100) String username,
            @NotBlank @Size(min = 4, max = 100) String password,
            @NotNull Role role,
            String name,
            Double latitude,
            Double longitude,
            Integer capacity
    ) {}

    public record LoginRequest(
            @NotBlank String username,
            @NotBlank String password
    ) {}

    public record AuthResponse(
            String token,
            String username,
            Role role,
            String actorId,
            long expiresInMs
    ) {}
}
