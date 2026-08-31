package com.agromall.platform.api;

import com.agromall.auth.security.JwtService;
import com.agromall.common.api.ApiResponse;
import com.agromall.platform.application.ProcurementService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.List;

@RestController
@RequestMapping("/api/admin/procurements")
public class AdminProcurementController {

    private final ProcurementService service;

    public AdminProcurementController(ProcurementService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResponse<List<ProcurementView>> list() {
        return ApiResponse.ok(service.listAll());
    }

    @PostMapping
    public ApiResponse<ProcurementView> create(@AuthenticationPrincipal JwtService.JwtPrincipal principal,
                                               @Valid @RequestBody CreateProcurementRequest request) {
        return ApiResponse.ok(service.create(principal.userId(), request));
    }

    @PatchMapping("/{id}/cancel")
    public ApiResponse<ProcurementView> cancel(@PathVariable long id) {
        return ApiResponse.ok(service.cancel(id));
    }
}
