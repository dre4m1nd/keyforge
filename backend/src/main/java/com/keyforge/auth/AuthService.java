package com.keyforge.auth;

import com.keyforge.audit.AuditService;
import com.keyforge.auth.dto.ChangePasswordRequest;
import com.keyforge.auth.dto.LoginResponse;
import com.keyforge.auth.dto.UserView;
import com.keyforge.auth.dto.UserViewMapper;
import com.keyforge.common.ApiException;
import com.keyforge.common.Actor;
import com.keyforge.common.ErrorCode;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserMapper userMapper;
    private final PasswordHasher passwordHasher;
    private final ActorProvider actorProvider;
    private final AuditService auditService;
    private final Clock clock;
    private final int maxFailures;
    private final java.time.Duration lockDuration;
    private final long sessionSeconds;

    public AuthService(UserMapper userMapper, PasswordHasher passwordHasher, ActorProvider actorProvider,
                       AuditService auditService, Clock clock, com.keyforge.config.KeyForgeProperties properties) {
        this.userMapper = userMapper;
        this.passwordHasher = passwordHasher;
        this.actorProvider = actorProvider;
        this.auditService = auditService;
        this.clock = clock;
        this.maxFailures = properties.loginMaxFailures();
        this.lockDuration = properties.loginLockDuration();
        this.sessionSeconds = properties.sessionTimeout().toSeconds();
    }

    public LoginResponse login(String username, String password) {
        UserRow user = userMapper.findByUsername(username);
        Instant now = Instant.now(clock);
        if (user == null) {
            passwordHasher.verifyDummy(password);
            throw new ApiException(ErrorCode.INVALID_CREDENTIALS, "invalid username or password");
        }
        if (!"ACTIVE".equals(user.getState())) {
            throw new ApiException(ErrorCode.ACCOUNT_LOCKED, "account is locked or disabled");
        }
        if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(now)) {
            throw new ApiException(ErrorCode.ACCOUNT_LOCKED, "account is locked or disabled");
        }
        if (!passwordHasher.matches(password, user.getPasswordHash())) {
            userMapper.incrementFailure(user.getId(), maxFailures, now.plus(lockDuration), now);
            UserRow updated = userMapper.findById(user.getId());
            if (updated != null && updated.getFailedAttempts() >= maxFailures) {
                throw new ApiException(ErrorCode.ACCOUNT_LOCKED, "account is locked or disabled");
            }
            throw new ApiException(ErrorCode.INVALID_CREDENTIALS, "invalid username or password");
        }
        if (user.getFailedAttempts() > 0 || user.getLockedUntil() != null) {
            userMapper.resetFailures(user.getId(), now);
            user = userMapper.findById(user.getId());
        }

        cn.dev33.satoken.stp.StpUtil.login(user.getId().toString());
        String token = cn.dev33.satoken.stp.StpUtil.getTokenValue();
        UserView view = UserViewMapper.from(user);
        if (user.isMustChangePassword()) {
            throw new ApiException(ErrorCode.PASSWORD_CHANGE_REQUIRED,
                    "password change required before using the service", token,
                    Map.of("token", token, "user", view));
        }
        auditService.record(new Actor(user.getId(), user.getUsername(), user.getRole()),
                "LOGIN_SUCCESS", "USER", user.getId().toString(), "SUCCESS", null,
                Map.of("username", user.getUsername()));
        return new LoginResponse(token, "Bearer", sessionSeconds, view);
    }

    @Transactional
    public void changePassword(ChangePasswordRequest request) {
        UserRow user = actorProvider.currentUser();
        if (!passwordHasher.matches(request.oldPassword(), user.getPasswordHash())) {
            throw new ApiException(ErrorCode.INVALID_CREDENTIALS, "invalid username or password");
        }
        PasswordHasher.validatePolicy(user.getUsername(), request.newPassword());
        userMapper.updatePassword(user.getId(), passwordHasher.hash(request.newPassword()), Instant.now(clock));
        String loginId = user.getId().toString();
        cn.dev33.satoken.stp.StpUtil.kickout(loginId);
        auditService.record(new Actor(user.getId(), user.getUsername(), user.getRole()),
                "PASSWORD_CHANGE", "USER", loginId, "SUCCESS", null, Map.of());
    }

    public void logout() {
        cn.dev33.satoken.stp.StpUtil.logout();
    }

    public UserView me() {
        return UserViewMapper.from(actorProvider.currentUser());
    }

    public UUID loginId() {
        return UUID.fromString(cn.dev33.satoken.stp.StpUtil.getLoginIdAsString());
    }
}
