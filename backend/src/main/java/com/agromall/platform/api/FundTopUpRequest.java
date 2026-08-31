package com.agromall.platform.api;
import jakarta.validation.constraints.DecimalMin; import jakarta.validation.constraints.NotBlank; import java.math.BigDecimal;
public record FundTopUpRequest(@DecimalMin(value="0.01") BigDecimal amount, @NotBlank String source, @NotBlank String reason) {}
