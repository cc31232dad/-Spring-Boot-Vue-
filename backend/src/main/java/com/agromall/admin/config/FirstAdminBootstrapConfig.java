package com.agromall.admin.config;

import com.agromall.admin.application.AdminSystemService;
import com.agromall.auth.api.RegisterRequest;
import jakarta.validation.Validator;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import java.nio.charset.StandardCharsets;

@Configuration(proxyBeanMethods = false)
public class FirstAdminBootstrapConfig {
    @Bean
    @ConditionalOnProperty(name = "agromall.bootstrap-admin.enabled", havingValue = "true")
    ApplicationRunner initializeFirstAdmin(AdminSystemService admins, Validator validator, Environment environment) {
        return args -> {
            var request = new RegisterRequest(
                    environment.getProperty("agromall.bootstrap-admin.username"),
                    environment.getProperty("agromall.bootstrap-admin.password"),
                    environment.getProperty("agromall.bootstrap-admin.phone"));
            if (!validator.validate(request).isEmpty() || request.password().length() < 12
                    || request.password().getBytes(StandardCharsets.UTF_8).length > 72) {
                throw new IllegalStateException("初始化管理员参数不合规：检查用户名、手机号和至少 12 字符的密码");
            }
            boolean created = admins.initializeSuperAdmin(request);
            LoggerFactory.getLogger(FirstAdminBootstrapConfig.class).info(
                    created ? "首个超级管理员已初始化" : "超级管理员已存在，跳过初始化");
        };
    }
}
