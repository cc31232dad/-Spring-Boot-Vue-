package com.agromall.admin.application;

import com.agromall.admin.api.AdminAuditLogView;
import com.agromall.admin.api.AdminUserView;
import com.agromall.admin.infrastructure.AdminAuditLogMapper;
import com.agromall.auth.api.RegisterRequest;
import com.agromall.common.exception.BusinessException;
import com.agromall.common.exception.ErrorCode;
import com.agromall.user.domain.Role;
import com.agromall.user.domain.User;
import com.agromall.user.infrastructure.RoleMapper;
import com.agromall.user.infrastructure.UserMapper;
import com.agromall.user.infrastructure.UserRoleMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class AdminSystemService {
    private final UserMapper userMapper;
    private final RoleMapper roleMapper;
    private final UserRoleMapper userRoleMapper;
    private final BCryptPasswordEncoder passwordEncoder;
    private final AdminAuditLogMapper auditLogMapper;

    public AdminSystemService(UserMapper userMapper, RoleMapper roleMapper, UserRoleMapper userRoleMapper,
                              BCryptPasswordEncoder passwordEncoder, AdminAuditLogMapper auditLogMapper) {
        this.userMapper = userMapper;
        this.roleMapper = roleMapper;
        this.userRoleMapper = userRoleMapper;
        this.passwordEncoder = passwordEncoder;
        this.auditLogMapper = auditLogMapper;
    }

    @Transactional
    public AdminUserView createAdmin(RegisterRequest request) {
        Role admin = roleMapper.selectOne(Wrappers.<Role>lambdaQuery().eq(Role::getCode, "ADMIN"));
        return createAccount(request, admin.getId());
    }

    @Transactional
    public boolean initializeSuperAdmin(RegisterRequest request) {
        Long roleId = roleMapper.lockRoleId("SUPER_ADMIN");
        if (roleId == null) throw new IllegalStateException("超级管理员角色尚未完成迁移");
        if (roleMapper.countAssignedUsers(roleId) > 0) return false;
        createAccount(request, roleId);
        return true;
    }

    private AdminUserView createAccount(RegisterRequest request, Long roleId) {
        if (userMapper.selectByUsername(request.username()).isPresent()
                || userMapper.selectOne(Wrappers.<User>lambdaQuery().eq(User::getPhone, request.phone())) != null) {
            throw new BusinessException(ErrorCode.USER_ALREADY_EXISTS);
        }
        User user = User.create(request.username(), passwordEncoder.encode(request.password()), request.phone());
        userMapper.insert(user);
        userRoleMapper.insert(user.getId(), roleId);
        return toAdminView(user, roleMapper.selectCodesByUserId(user.getId()));
    }

    public List<AdminUserView> admins() {
        return userMapper.selectList(null).stream().map(user -> {
            var roles = roleMapper.selectCodesByUserId(user.getId());
            return roles.contains("ADMIN") || roles.contains("SUPER_ADMIN") ? toAdminView(user, roles) : null;
        }).filter(java.util.Objects::nonNull).toList();
    }

    public List<AdminAuditLogView> auditLogs() {
        return auditLogMapper.recent().stream().map(log -> {
            User actor = log.getActorId() == null ? null : userMapper.selectById(log.getActorId());
            return new AdminAuditLogView(log.getId(), log.getActorId(), actor == null ? "系统" : actor.getUsername(),
                    log.getHttpMethod(), log.getResourcePath(), log.getResponseStatus(), log.getCreatedAt());
        }).toList();
    }

    private AdminUserView toAdminView(User user, java.util.Set<String> roles) {
        return new AdminUserView(user.getId(), user.getUsername(), user.getPhone(), user.getEnabled(), roles, user.getCreatedAt());
    }
}
