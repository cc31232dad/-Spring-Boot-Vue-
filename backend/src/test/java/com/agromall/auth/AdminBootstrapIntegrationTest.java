package com.agromall.auth;

import com.agromall.admin.application.AdminSystemService;
import com.agromall.auth.api.RegisterRequest;
import com.agromall.user.infrastructure.RoleMapper;
import com.agromall.user.infrastructure.UserMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Transactional
class AdminBootstrapIntegrationTest {
    @Autowired AdminSystemService admins;
    @Autowired UserMapper users;
    @Autowired RoleMapper roles;
    @Autowired BCryptPasswordEncoder passwords;

    @Test
    void bootstrapsOneSuperAdminAndLeavesExistingAccountUntouched() {
        var request = new RegisterRequest("first_platform_admin", "FirstPlatformAdmin2026", "13900000908");
        assertThat(admins.initializeSuperAdmin(request)).isTrue();
        var created = users.selectByUsername(request.username()).orElseThrow();
        assertThat(roles.selectCodesByUserId(created.getId())).containsExactly("SUPER_ADMIN");
        assertThat(passwords.matches(request.password(), created.getPasswordHash())).isTrue();

        var replacement = new RegisterRequest("second_platform_admin", "ReplacementAccount2026", "13900000909");
        assertThat(admins.initializeSuperAdmin(replacement)).isFalse();
        assertThat(users.selectByUsername(replacement.username())).isEmpty();
        assertThat(users.selectByUsername(request.username()).orElseThrow().getPasswordHash()).isEqualTo(created.getPasswordHash());
    }
}
