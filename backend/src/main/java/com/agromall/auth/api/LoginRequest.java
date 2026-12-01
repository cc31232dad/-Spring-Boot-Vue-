package com.agromall.auth.api;

import jakarta.validation.constraints.NotBlank;

public record LoginRequest(
        @NotBlank
        String username,

        @NotBlank
        String password,

        String role,

        Boolean rememberMe
) {
    public LoginRequest(String username, String password, String role) {
        this(username, password, role, false);
    }
}
