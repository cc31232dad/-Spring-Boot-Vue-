package com.agromall.platform.api;
import jakarta.validation.constraints.*; import java.math.BigDecimal; import java.time.LocalDateTime;
public record CreateProcurementRequest(@NotNull Long farmerId,@NotNull Long sourceProductId,@Min(1) int quantity,@DecimalMin("0.01") BigDecimal unitPrice,@NotNull LocalDateTime deliveryDeadline,String note) {}
