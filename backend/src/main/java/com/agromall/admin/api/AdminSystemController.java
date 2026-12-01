package com.agromall.admin.api;

import com.agromall.admin.application.AdminSystemService;
import com.agromall.auth.api.RegisterRequest;
import com.agromall.common.api.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/admin/system")
public class AdminSystemController {
    private final AdminSystemService adminSystemService;

    public AdminSystemController(AdminSystemService adminSystemService) {
        this.adminSystemService = adminSystemService;
    }

    @GetMapping("/admins")
    public ApiResponse<List<AdminUserView>> admins() {
        return ApiResponse.ok(adminSystemService.admins());
    }

    @PostMapping("/admins")
    public ApiResponse<AdminUserView> createAdmin(@Valid @RequestBody RegisterRequest request) {
        return ApiResponse.ok(adminSystemService.createAdmin(request));
    }

    @GetMapping("/audit-logs")
    public ApiResponse<List<AdminAuditLogView>> auditLogs() {
        return ApiResponse.ok(adminSystemService.auditLogs());
    }
}
