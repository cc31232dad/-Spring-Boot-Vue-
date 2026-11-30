package com.agromall.platform.api;

import com.agromall.platform.domain.PlatformProcurement;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record ProcurementView(Long id, String procurementNo, Long farmerId, String farmerName,
                              Long sourceProductId, String productName, String productImageUrl,
                              Long platformProductId, String status, Integer quantity, BigDecimal unitPrice,
                              BigDecimal totalAmount, LocalDateTime deliveryDeadline, String note,
                              String returnReason, LocalDateTime createdAt) {
    public static ProcurementView from(PlatformProcurement p) {
        return new ProcurementView(p.getId(), p.getProcurementNo(), p.getFarmerId(), p.getFarmerName(),
                p.getSourceProductId(), p.getProductName(), p.getProductImageUrl(), p.getPlatformProductId(),
                p.getStatus(), p.getQuantity(), p.getUnitPrice(), p.getTotalAmount(), p.getDeliveryDeadline(),
                p.getNote(), p.getReturnReason(), p.getCreatedAt());
    }
}
