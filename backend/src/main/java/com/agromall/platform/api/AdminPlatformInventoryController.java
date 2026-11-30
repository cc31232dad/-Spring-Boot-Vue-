package com.agromall.platform.api;

import com.agromall.auth.security.JwtService;
import com.agromall.common.api.ApiResponse;
import com.agromall.platform.application.PlatformInventoryService;
import com.agromall.platform.application.ProcurementService;
import com.agromall.platform.domain.PlatformInventory;
import com.agromall.platform.domain.PlatformStockLedger;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
public class AdminPlatformInventoryController {
    private final ProcurementService procurements;
    private final PlatformInventoryService inventory;
    public AdminPlatformInventoryController(ProcurementService procurements, PlatformInventoryService inventory) {
        this.procurements = procurements; this.inventory = inventory;
    }
    @PatchMapping("/api/admin/procurements/{id}/receive")
    public ApiResponse<ProcurementView> receive(@AuthenticationPrincipal JwtService.JwtPrincipal p, @PathVariable long id) {
        return ApiResponse.ok(procurements.receive(p.userId(), id));
    }
    @GetMapping("/api/admin/platform/inventory")
    public ApiResponse<List<PlatformInventoryView>> list() { return ApiResponse.ok(inventory.listViews()); }
    @GetMapping("/api/admin/platform/inventory/{productId}/ledger")
    public ApiResponse<List<PlatformStockLedger>> ledger(@PathVariable Long productId) {
        return ApiResponse.ok(inventory.ledger(productId));
    }
    @GetMapping("/api/admin/platform/inventory/ledger")
    public ApiResponse<List<PlatformStockLedger>> ledger() { return ApiResponse.ok(inventory.ledger()); }
}
