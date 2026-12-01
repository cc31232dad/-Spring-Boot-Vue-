package com.agromall.aftersale.api;

import com.agromall.aftersale.application.AfterSaleService;
import com.agromall.auth.security.JwtService;
import com.agromall.common.api.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class AfterSaleController {
    private final AfterSaleService afterSaleService;

    public AfterSaleController(AfterSaleService afterSaleService) {
        this.afterSaleService = afterSaleService;
    }

    @PostMapping("/api/after-sales")
    public ApiResponse<AfterSaleView> apply(@AuthenticationPrincipal JwtService.JwtPrincipal principal,
                                            @Valid @RequestBody CreateAfterSaleRequest request) {
        return ApiResponse.ok(afterSaleService.apply(principal.userId(), request));
    }

    @GetMapping("/api/after-sales/my")
    public ApiResponse<List<AfterSaleView>> mine(@AuthenticationPrincipal JwtService.JwtPrincipal principal) {
        return ApiResponse.ok(afterSaleService.myRequests(principal.userId()));
    }

    @PostMapping("/api/after-sales/{id}/return")
    public ApiResponse<AfterSaleView> returnGoods(@AuthenticationPrincipal JwtService.JwtPrincipal principal,
                                                  @PathVariable Long id,
                                                  @Valid @RequestBody ReturnAfterSaleRequest request) {
        return ApiResponse.ok(afterSaleService.returnGoods(principal.userId(), id, request));
    }

    @PatchMapping("/api/after-sales/{id}/cancel")
    public ApiResponse<AfterSaleView> cancel(@AuthenticationPrincipal JwtService.JwtPrincipal principal,
                                             @PathVariable Long id) {
        return ApiResponse.ok(afterSaleService.cancel(principal.userId(), id));
    }

    @GetMapping("/api/admin/after-sales")
    public ApiResponse<List<AfterSaleView>> all() {
        return ApiResponse.ok(afterSaleService.allRequests());
    }

    @PatchMapping("/api/admin/after-sales/{id}/review")
    public ApiResponse<AfterSaleView> review(@AuthenticationPrincipal JwtService.JwtPrincipal principal,
                                             @PathVariable Long id,
                                             @Valid @RequestBody AfterSaleReviewRequest request) {
        return ApiResponse.ok(afterSaleService.review(principal.userId(), id, request));
    }

    @PatchMapping("/api/admin/after-sales/{id}/refund")
    public ApiResponse<AfterSaleView> refund(@AuthenticationPrincipal JwtService.JwtPrincipal principal,
                                             @PathVariable Long id) {
        return ApiResponse.ok(afterSaleService.refundReturned(principal.userId(), id));
    }
}
