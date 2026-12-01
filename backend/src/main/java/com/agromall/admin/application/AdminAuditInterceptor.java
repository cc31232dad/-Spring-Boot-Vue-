package com.agromall.admin.application;

import com.agromall.admin.domain.AdminAuditLog;
import com.agromall.admin.infrastructure.AdminAuditLogMapper;
import com.agromall.auth.security.JwtService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Set;

@Component
public class AdminAuditInterceptor implements HandlerInterceptor {
    private static final Logger log = LoggerFactory.getLogger(AdminAuditInterceptor.class);
    private static final Set<String> WRITE_METHODS = Set.of("POST", "PUT", "PATCH", "DELETE");
    private final AdminAuditLogMapper auditLogMapper;

    public AdminAuditInterceptor(AdminAuditLogMapper auditLogMapper) {
        this.auditLogMapper = auditLogMapper;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception exception) {
        if (!WRITE_METHODS.contains(request.getMethod())) return;
        Object principal = SecurityContextHolder.getContext().getAuthentication() == null ? null
                : SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        if (!(principal instanceof JwtService.JwtPrincipal jwtPrincipal)) return;
        try {
            auditLogMapper.insert(AdminAuditLog.create(jwtPrincipal.userId(), request.getMethod(),
                    request.getRequestURI(), response.getStatus()));
        } catch (RuntimeException auditException) {
            log.warn("Failed to write administrator audit log", auditException);
        }
    }
}
