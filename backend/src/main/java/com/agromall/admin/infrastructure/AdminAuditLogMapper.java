package com.agromall.admin.infrastructure;

import com.agromall.admin.domain.AdminAuditLog;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface AdminAuditLogMapper extends BaseMapper<AdminAuditLog> {
    default List<AdminAuditLog> recent() {
        return selectList(Wrappers.<AdminAuditLog>lambdaQuery().orderByDesc(AdminAuditLog::getCreatedAt).last("LIMIT 200"));
    }
}
