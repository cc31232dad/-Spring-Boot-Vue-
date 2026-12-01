package com.agromall.admin.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@TableName("admin_audit_logs")
public class AdminAuditLog {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long actorId;
    private String httpMethod;
    private String resourcePath;
    private Integer responseStatus;
    private LocalDateTime createdAt;

    public static AdminAuditLog create(Long actorId, String method, String path, Integer status) {
        AdminAuditLog log = new AdminAuditLog();
        log.actorId = actorId;
        log.httpMethod = method;
        log.resourcePath = path;
        log.responseStatus = status;
        return log;
    }
}
