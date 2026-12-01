package com.agromall.aftersale.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateAfterSaleRequest(
        @NotNull Long orderId,
        @NotBlank @Pattern(regexp = "REFUND|RETURN_REFUND") String type,
        @NotBlank @Size(max = 500) String reason,
        @Size(max = 500) String evidenceUrl
) {
}
