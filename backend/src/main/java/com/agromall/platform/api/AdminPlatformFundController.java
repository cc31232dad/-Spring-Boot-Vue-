package com.agromall.platform.api;

import com.agromall.auth.security.JwtService;
import com.agromall.common.api.ApiResponse;
import com.agromall.platform.application.PlatformFundService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/admin/platform/funds")
public class AdminPlatformFundController {
    private final PlatformFundService service;
    public AdminPlatformFundController(PlatformFundService service) { this.service = service; }
    @GetMapping
    public ApiResponse<FundAccountView> account() { return ApiResponse.ok(service.account()); }
    @GetMapping("/ledger")
    public ApiResponse<List<FundLedgerView>> ledger() { return ApiResponse.ok(service.ledger()); }
    @PostMapping("/top-ups")
    public ApiResponse<FundAccountView> topUp(@AuthenticationPrincipal JwtService.JwtPrincipal principal,
                                             @Valid @RequestBody FundTopUpRequest request) {
        return ApiResponse.ok(service.topUp(principal.userId(), request));
    }
}
