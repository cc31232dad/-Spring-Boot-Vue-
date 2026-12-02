package com.agromall.platform.api;

import com.agromall.auth.security.JwtService;
import com.agromall.common.api.ApiResponse;
import com.agromall.platform.application.ProcurementService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/admin/procurements")
public class AdminProcurementController {
    private final ProcurementService service;
    public AdminProcurementController(ProcurementService service) { this.service = service; }

    @GetMapping
    public ApiResponse<List<ProcurementView>> list() { return ApiResponse.ok(service.listAll()); }

    @GetMapping("/{id}/trace")
    public ApiResponse<ProcurementTraceView> trace(@PathVariable long id) {
        return ApiResponse.ok(service.trace(id));
    }

    @PostMapping
    public ApiResponse<ProcurementView> create(@AuthenticationPrincipal JwtService.JwtPrincipal principal,
                                              @Valid @RequestBody CreateProcurementRequest request) {
        return ApiResponse.ok(service.create(principal.userId(), request));
    }

    @PatchMapping("/{id}/cancel")
    public ApiResponse<ProcurementView> cancel(@AuthenticationPrincipal JwtService.JwtPrincipal principal,
                                              @PathVariable long id) {
        return ApiResponse.ok(service.cancel(id, principal.userId()));
    }

    @PatchMapping("/{id}/reject-receipt")
    public ApiResponse<ProcurementView> rejectReceipt(@AuthenticationPrincipal JwtService.JwtPrincipal principal,
                                                     @PathVariable long id, @Valid @RequestBody RejectReceiptRequest request) {
        return ApiResponse.ok(service.rejectReceipt(principal.userId(), id, request.reason()));
    }
}
