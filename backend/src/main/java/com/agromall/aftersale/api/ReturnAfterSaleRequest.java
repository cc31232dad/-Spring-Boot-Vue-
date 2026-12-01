package com.agromall.aftersale.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ReturnAfterSaleRequest(
        @NotBlank @Size(max = 50) String carrier,
        @NotBlank @Size(max = 80) String trackingNo
) {
}
