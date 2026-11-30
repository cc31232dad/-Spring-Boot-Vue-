package com.agromall.platform.api;
import jakarta.validation.constraints.*; import java.math.BigDecimal; import java.time.LocalDateTime;
public record CreateProcurementRequest(@NotNull @Positive Long farmerId,@NotNull @Positive Long sourceProductId,@Min(1) int quantity,@NotNull @DecimalMin("0.01") @Digits(integer=8,fraction=2) BigDecimal unitPrice,@NotNull @Future LocalDateTime deliveryDeadline,@Size(max=500) String note) {}
