package com.agromall.platform.api;

import com.agromall.auth.security.JwtService;
import com.agromall.common.api.ApiResponse;
import com.agromall.platform.application.ProcurementService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/farmer/procurements")
public class FarmerProcurementController {
    private final ProcurementService service;
    public FarmerProcurementController(ProcurementService service) { this.service = service; }
    @GetMapping
    public ApiResponse<List<ProcurementView>> list(@AuthenticationPrincipal JwtService.JwtPrincipal principal) {
        return ApiResponse.ok(service.listForFarmer(principal.userId()));
    }
    @GetMapping("/{id}/history")
    public ApiResponse<List<ProcurementEventView>> history(
            @AuthenticationPrincipal JwtService.JwtPrincipal principal, @PathVariable long id) {
        return ApiResponse.ok(service.farmerHistory(principal.userId(), id));
    }
    @PatchMapping("/{id}/accept")
    public ApiResponse<ProcurementView> accept(@AuthenticationPrincipal JwtService.JwtPrincipal principal, @PathVariable long id) {
        return ApiResponse.ok(service.accept(principal.userId(), id));
    }
    @PatchMapping("/{id}/reject")
    public ApiResponse<ProcurementView> reject(@AuthenticationPrincipal JwtService.JwtPrincipal principal, @PathVariable long id) {
        return ApiResponse.ok(service.reject(principal.userId(), id));
    }
    @PatchMapping("/{id}/ship")
    public ApiResponse<ProcurementView> ship(@AuthenticationPrincipal JwtService.JwtPrincipal principal, @PathVariable long id) {
        return ApiResponse.ok(service.ship(principal.userId(), id));
    }
    @PatchMapping("/{id}/confirm-return")
    public ApiResponse<ProcurementView> confirmReturn(@AuthenticationPrincipal JwtService.JwtPrincipal principal, @PathVariable long id) {
        return ApiResponse.ok(service.confirmReturn(principal.userId(), id));
    }
}
