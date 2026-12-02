package com.agromall.platform.api;

import java.time.LocalDateTime;

public record ProcurementEventView(Long id, String action, String fromStatus, String toStatus,
                                   Long operatorId, String operatorName, String note, LocalDateTime createdAt) {}
