package com.agromall.auth.application;

import com.agromall.auth.api.ForgotPasswordRequest;
import com.agromall.auth.api.ForgotPasswordView;
import com.agromall.auth.api.LoginRequest;
import com.agromall.auth.api.PasswordResetRequest;
import com.agromall.auth.api.RegisterRequest;
import com.agromall.auth.api.TokenView;
import com.agromall.auth.api.UserSessionView;
import com.agromall.auth.domain.PasswordResetToken;
import com.agromall.auth.infrastructure.PasswordResetTokenMapper;
import com.agromall.auth.security.JwtService;
import com.agromall.common.exception.BusinessException;
import com.agromall.common.exception.ErrorCode;
import com.agromall.farmer.domain.FarmerApplicationStatus;
import com.agromall.farmer.infrastructure.FarmerProfileMapper;
import com.agromall.user.domain.Role;
import com.agromall.user.domain.User;
import com.agromall.user.infrastructure.RoleMapper;
import com.agromall.user.infrastructure.UserMapper;
import com.agromall.user.infrastructure.UserRoleMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Set;
import java.util.UUID;

@Service
public class AuthService {

    private static final String USER_ROLE = "USER";
    private static final int RESET_MINUTES = 15;
    private static final String RESET_MESSAGE = "如果账号存在，密码重置凭证将在15分钟内有效。";

    private final UserMapper userMapper;
    private final RoleMapper roleMapper;
    private final UserRoleMapper userRoleMapper;
    private final BCryptPasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final FarmerProfileMapper farmerProfileMapper;
    private final PasswordResetTokenMapper resetTokenMapper;
    private final String environment;

    public AuthService(
            UserMapper userMapper,
            RoleMapper roleMapper,
            UserRoleMapper userRoleMapper,
            BCryptPasswordEncoder passwordEncoder,
            JwtService jwtService,
            FarmerProfileMapper farmerProfileMapper,
            PasswordResetTokenMapper resetTokenMapper,
            @Value("${agromall.environment:dev}") String environment
    ) {
        this.userMapper = userMapper;
        this.roleMapper = roleMapper;
        this.userRoleMapper = userRoleMapper;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.farmerProfileMapper = farmerProfileMapper;
        this.resetTokenMapper = resetTokenMapper;
        this.environment = environment;
    }

    @Transactional
    public UserSessionView register(RegisterRequest request) {
        if (userMapper.selectByUsername(request.username()).isPresent()
                || userMapper.selectOne(Wrappers.<User>lambdaQuery()
                .eq(User::getPhone, request.phone())) != null) {
            throw new BusinessException(ErrorCode.USER_ALREADY_EXISTS);
        }

        User user = User.create(request.username(), passwordEncoder.encode(request.password()), request.phone());
        userMapper.insert(user);

        Role userRole = roleMapper.selectOne(Wrappers.<Role>lambdaQuery()
                .eq(Role::getCode, USER_ROLE));
        userRoleMapper.insert(user.getId(), userRole.getId());

        return new UserSessionView(user.getId(), user.getUsername(), roleMapper.selectCodesByUserId(user.getId()));
    }

    public TokenView login(LoginRequest request) {
        User user = userMapper.selectByUsernameOrPhone(request.username())
                .filter(candidate -> passwordEncoder.matches(request.password(), candidate.getPasswordHash()))
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_CREDENTIALS));

        var roles = roleMapper.selectCodesByUserId(user.getId());
        if (request.role() != null && !request.role().isBlank() && !hasRequestedRole(roles, request.role()))
            throw new BusinessException(ErrorCode.FORBIDDEN);
        if (Boolean.FALSE.equals(user.getEnabled())) throw new BusinessException(ErrorCode.FORBIDDEN);
        if (roles.contains("FARMER")) {
            var profile = farmerProfileMapper.selectOne(Wrappers.<com.agromall.farmer.domain.FarmerProfile>lambdaQuery()
                    .eq(com.agromall.farmer.domain.FarmerProfile::getUserId, user.getId()));
            if (profile != null && profile.getStatus() == FarmerApplicationStatus.PENDING)
                throw new BusinessException(ErrorCode.FARMER_APPLICATION_PENDING);
            if (profile != null && profile.getStatus() == FarmerApplicationStatus.REJECTED)
                throw new BusinessException(ErrorCode.FARMER_APPLICATION_REJECTED);
        }

        return TokenView.bearer(jwtService.issue(user, roles, Boolean.TRUE.equals(request.rememberMe())));
    }

    public UserSessionView session(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) throw new BusinessException(ErrorCode.USER_NOT_FOUND);
        return new UserSessionView(user.getId(), user.getUsername(), roleMapper.selectCodesByUserId(user.getId()));
    }

    @Transactional
    public ForgotPasswordView forgotPassword(ForgotPasswordRequest request) {
        User user = userMapper.selectByUsernameOrPhone(request.identifier().trim()).orElse(null);
        if (user == null) return new ForgotPasswordView(RESET_MESSAGE, null, null);
        LocalDateTime now = LocalDateTime.now();
        String rawToken = UUID.randomUUID().toString().replace("-", "")
                + UUID.randomUUID().toString().replace("-", "");
        LocalDateTime expiresAt = now.plusMinutes(RESET_MINUTES);
        resetTokenMapper.invalidateAllForUser(user.getId(), now);
        resetTokenMapper.insert(PasswordResetToken.create(user.getId(), hash(rawToken), expiresAt));
        boolean exposeDevelopmentReset = "dev".equals(environment) || "test".equals(environment);
        String exposedToken = exposeDevelopmentReset ? rawToken : null;
        return new ForgotPasswordView(RESET_MESSAGE, exposedToken, exposeDevelopmentReset ? expiresAt : null);
    }

    @Transactional
    public void resetPassword(PasswordResetRequest request) {
        PasswordResetToken token = resetTokenMapper.selectByHash(hash(request.token().trim()));
        LocalDateTime now = LocalDateTime.now();
        if (token == null || token.getUsedAt() != null || !token.getExpiresAt().isAfter(now)) {
            throw new BusinessException(ErrorCode.PASSWORD_RESET_INVALID);
        }
        User user = userMapper.selectById(token.getUserId());
        if (user == null) throw new BusinessException(ErrorCode.PASSWORD_RESET_INVALID);
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        user.setVersion((user.getVersion() == null ? 0 : user.getVersion()) + 1);
        userMapper.updateById(user);
        if (resetTokenMapper.markUsed(token.getId(), now) != 1) {
            throw new BusinessException(ErrorCode.PASSWORD_RESET_INVALID);
        }
    }

    private boolean hasRequestedRole(Set<String> roles, String requestedRole) {
        return roles.contains(requestedRole) || ("ADMIN".equals(requestedRole) && roles.contains("SUPER_ADMIN"));
    }

    private String hash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
