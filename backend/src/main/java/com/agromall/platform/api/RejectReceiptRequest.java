package com.agromall.platform.api;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
public record RejectReceiptRequest(@NotBlank @Size(max=255) String reason) {}
