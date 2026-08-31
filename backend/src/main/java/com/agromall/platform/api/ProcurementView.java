package com.agromall.platform.api;
import com.agromall.platform.domain.PlatformProcurement; public record ProcurementView(Long id,String status,Integer quantity,java.math.BigDecimal unitPrice,java.math.BigDecimal totalAmount){ public static ProcurementView from(PlatformProcurement p){return new ProcurementView(p.getId(),p.getStatus(),p.getQuantity(),p.getUnitPrice(),p.getTotalAmount());}}
