package com.agromall.auth.api;

import java.time.LocalDateTime;

public record ForgotPasswordView(String message, String resetToken, LocalDateTime expiresAt) {
}
