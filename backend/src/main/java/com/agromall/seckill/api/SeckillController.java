package com.agromall.seckill.api;

import com.agromall.auth.security.JwtService;
import com.agromall.common.api.ApiResponse;
import com.agromall.seckill.application.SeckillAsyncService;
import com.agromall.seckill.application.SeckillService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/seckill")
public class SeckillController {
    private final SeckillService service;
    private final SeckillAsyncService asyncService;
    private final boolean asyncEnabled;

    public SeckillController(SeckillService service, SeckillAsyncService asyncService,
                             @Value("${agromall.seckill.async-enabled:true}") boolean asyncEnabled) {
        this.service = service;
        this.asyncService = asyncService;
        this.asyncEnabled = asyncEnabled;
    }

    @GetMapping
    public ApiResponse<List<SeckillActivityView>> list() {
        return ApiResponse.ok(service.listPublished().stream().map(service::toView).toList());
    }

    @GetMapping("/{id}")
    public ApiResponse<SeckillActivityView> detail(@PathVariable Long id) {
        var activity=service.get(id);
        if (!"PUBLISHED".equals(activity.getStatus())) {
            throw new com.agromall.common.exception.BusinessException(com.agromall.common.exception.ErrorCode.SECKILL_ACTIVITY_NOT_FOUND);
        }
        return ApiResponse.ok(service.toView(activity));
    }

    @PostMapping("/{id}/rush")
    public ResponseEntity<ApiResponse<SeckillRushResult>> rush(@AuthenticationPrincipal JwtService.JwtPrincipal principal,
                                                               @PathVariable Long id, @Valid @RequestBody SeckillRequest request) {
        requireBuyer(principal);
        if (asyncEnabled) {
            return ResponseEntity.status(HttpStatus.ACCEPTED)
                    .body(ApiResponse.ok(asyncService.submit(id, principal.userId(), request)));
        }
        var order = service.rush(id, principal.userId(), request);
        return ResponseEntity.ok(ApiResponse.ok(new SeckillRushResult(null, "SUCCESS", order.id(), order.orderNo(), null)));
    }

    @GetMapping("/requests/{requestId}")
    public ApiResponse<SeckillRushResult> result(@AuthenticationPrincipal JwtService.JwtPrincipal principal,
                                                  @PathVariable String requestId) {
        requireBuyer(principal);
        return ApiResponse.ok(asyncService.getResult(requestId, principal.userId()));
    }

    @GetMapping("/{id}/my-request")
    public ApiResponse<SeckillRushResult> latestResult(@AuthenticationPrincipal JwtService.JwtPrincipal principal,
                                                        @PathVariable Long id) {
        requireBuyer(principal);
        return ApiResponse.ok(asyncService.getLatestResult(id, principal.userId()));
    }

    private void requireBuyer(JwtService.JwtPrincipal principal) {
        if (principal == null || !principal.roles().contains("USER")) {
            throw new com.agromall.common.exception.BusinessException(com.agromall.common.exception.ErrorCode.FORBIDDEN);
        }
    }

    @org.springframework.web.bind.annotation.PatchMapping("/{id}/cancel")
    public ApiResponse<Void> cancel(@AuthenticationPrincipal JwtService.JwtPrincipal principal,
                                    @PathVariable Long id) {
        service.cancel(id, principal.userId());
        return ApiResponse.ok(null);
    }
}
