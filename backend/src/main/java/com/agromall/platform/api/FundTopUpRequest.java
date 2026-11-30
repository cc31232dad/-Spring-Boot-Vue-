package com.agromall.platform.api;
import jakarta.validation.constraints.*; import java.math.BigDecimal;
public record FundTopUpRequest(@NotNull @DecimalMin(value="0.01") @Digits(integer=12,fraction=2) BigDecimal amount, @NotBlank @Size(max=100) String source, @NotBlank @Size(max=255) String reason) {}
