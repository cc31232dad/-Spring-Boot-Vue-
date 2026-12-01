package com.agromall.aftersale.api;

import java.time.LocalDateTime;

public record AfterSaleView(Long id, String afterSaleNo, Long orderId, String orderNo, String type,
                            String reason, String evidenceUrl, String status, String reviewNote,
                            String returnCarrier, String returnTrackingNo, LocalDateTime refundedAt,
                            LocalDateTime createdAt, LocalDateTime updatedAt) {
}
