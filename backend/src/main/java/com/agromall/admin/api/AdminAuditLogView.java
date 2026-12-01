package com.agromall.admin.api;

import java.time.LocalDateTime;

public record AdminAuditLogView(Long id, Long actorId, String actorName, String httpMethod,
                                String resourcePath, Integer responseStatus, LocalDateTime createdAt) {
}
