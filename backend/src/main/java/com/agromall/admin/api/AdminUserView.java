package com.agromall.admin.api;

import java.time.LocalDateTime;
import java.util.Set;

public record AdminUserView(Long id, String username, String phone, Boolean enabled,
                            Set<String> roles, LocalDateTime createdAt) {
}
