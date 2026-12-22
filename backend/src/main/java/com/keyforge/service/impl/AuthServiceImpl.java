/**
 * 认证与账户会话服务实现。
 */
package com.keyforge.service.impl;

import com.keyforge.annotation.AuditLog;
import com.keyforge.service.AuthService;
import com.keyforge.pojo.entity.UserRow;
import com.keyforge.mapper.UserMapper;
import com.keyforge.security.ActorProvider;
import com.keyforge.security.PasswordHasher;
import com.keyforge.pojo.enums.AuditLevel;
import com.keyforge.pojo.request.ChangePasswordRequest;
import com.keyforge.pojo.response.LoginResponse;
import com.keyforge.pojo.request.RegisterRequest;
import com.keyforge.pojo.vo.UserVO;
import com.keyforge.common.Actor;
import com.keyforge.common.ApiException;
import com.keyforge.common.Denial;
import com.keyforge.common.DeniedException;
import com.keyforge.common.ErrorCode;
import com.keyforge.config.KeyForgeProperties;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthServiceImpl implements AuthService {

    private static final Pattern USERNAME = Pattern.compile("^[A-Za-z0-9._-]{3,32}$");

    private final UserMapper userMapper;
    private final PasswordHasher passwordHasher;
    private final ActorProvider actorProvider;
    private final Clock clock;
    private final int maxFailures;
    private final Duration lockDuration;
    private final long sessionSeconds;
    private final long defaultUserQuota;

    public AuthServiceImpl(UserMapper userMapper, PasswordHasher passwordHasher, ActorProvider actorProvider,
                       Clock clock, KeyForgeProperties properties) {
        this.userMapper = userMapper;
        this.passwordHasher = passwordHasher;
        this.actorProvider = actorProvider;
        this.clock = clock;
        this.maxFailures = properties.loginMaxFailures();
        this.lockDuration = properties.loginLockDuration();
        this.sessionSeconds = properties.sessionTimeout().toSeconds();
        this.defaultUserQuota = properties.defaultUserQuota();
    }

    @AuditLog(action = "USER_REGISTER", level = AuditLevel.L2, resourceType = "USER",
            resourceId = "#result.id().toString()",
            ownerId = "#result.id()",
            actor = "#audit.userActor(#result)",
            detail = "{'username': #result.username(), 'quotaLimit': #result.quotaLimit()}")
    @Transactional
    public UserVO register(RegisterRequest request) {
        if (request.username() == null || !USERNAME.matcher(request.username()).matches()) {
            throw new ApiException(ErrorCode.INVALID_REQUEST,
                    "username must be 3-32 characters of letters, digits, dot, dash or underscore");
        }
        PasswordHasher.validatePolicy(request.username(), request.password());
        if (userMapper.findByUsername(request.username()) != null) {
            throw new ApiException(ErrorCode.ACCOUNT_EXISTS);
        }
        Instant now = Instant.now(clock);
        UserRow user = new UserRow();
        user.setId(UUID.randomUUID());
        user.setUsername(request.username());
        user.setPasswordHash(passwordHasher.hash(request.password()));
        user.setRole("USER");
        user.setState("ACTIVE");
        user.setMustChangePassword(false);
        user.setFailedAttempts(0);
        user.setQuotaLimit(defaultUserQuota);
        user.setQuotaUsed(0);
        user.setCreatedAt(now);
        user.setUpdatedAt(now);
        try {
            userMapper.insert(user);
        } catch (DuplicateKeyException e) {
            throw new ApiException(ErrorCode.ACCOUNT_EXISTS);
        }
        return UserVOMapper.from(user);
    }

    @AuditLog(action = "LOGIN_SUCCESS", level = AuditLevel.L1, resourceType = "USER",
            resourceId = "#result.user().id().toString()",
            ownerId = "#result.user().id()",
            actor = "#audit.userActor(#result.user())",
            detail = "{'username': #result.user().username()}")
    public LoginResponse login(String username, String password) {
        UserRow user = userMapper.findByUsername(username);
        Instant now = Instant.now(clock);
        if (user == null) {
            passwordHasher.verifyDummy(password);
            throw new DeniedException(ErrorCode.INVALID_CREDENTIALS, "invalid username or password",
                    new Denial(null, AuditLevel.L3, "LOGIN_FAILED", "USER", null, null, false,
                            ErrorCode.INVALID_CREDENTIALS.code(), Map.of("username", username)));
        }
        if (!"ACTIVE".equals(user.getState())) {
            throw new DeniedException(ErrorCode.ACCOUNT_LOCKED, "account is locked, disabled or banned",
                    new Denial(null, AuditLevel.L3, "LOGIN_FAILED", "USER", user.getId().toString(),
                            user.getId(), false, ErrorCode.ACCOUNT_LOCKED.code(),
                            Map.of("username", username, "state", user.getState())));
        }
        if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(now)) {
            throw new DeniedException(ErrorCode.ACCOUNT_LOCKED, "account is locked, disabled or banned",
                    new Denial(null, AuditLevel.L3, "LOGIN_FAILED", "USER", user.getId().toString(),
                            user.getId(), false, ErrorCode.ACCOUNT_LOCKED.code(),
                            Map.of("username", username, "state", "LOCKED")));
        }
        if (!passwordHasher.matches(password, user.getPasswordHash())) {
            userMapper.incrementFailure(user.getId(), maxFailures, now.plus(lockDuration), now);
            UserRow updated = userMapper.findById(user.getId());
            boolean locked = updated != null && updated.getFailedAttempts() >= maxFailures;
            throw new DeniedException(locked ? ErrorCode.ACCOUNT_LOCKED : ErrorCode.INVALID_CREDENTIALS,
                    locked ? "account is locked, disabled or banned" : "invalid username or password",
                    new Denial(null, locked ? AuditLevel.L4 : AuditLevel.L3, "LOGIN_FAILED", "USER",
                            user.getId().toString(), user.getId(), false,
                            locked ? ErrorCode.ACCOUNT_LOCKED.code() : ErrorCode.INVALID_CREDENTIALS.code(),
                            Map.of("username", username, "locked", locked)));
        }
        if (user.getFailedAttempts() > 0 || user.getLockedUntil() != null) {
            userMapper.resetFailures(user.getId(), now);
            user = userMapper.findById(user.getId());
        }

        cn.dev33.satoken.stp.StpUtil.login(user.getId().toString());
        String token = cn.dev33.satoken.stp.StpUtil.getTokenValue();
        UserVO userVO = UserVOMapper.from(user);
        if (user.isMustChangePassword()) {
            throw new ApiException(ErrorCode.PASSWORD_CHANGE_REQUIRED,
                    "password change required before using the service", token,
                    Map.of("token", token, "user", userVO));
        }
        return new LoginResponse(token, "Bearer", sessionSeconds, userVO);
    }

    @AuditLog(action = "PASSWORD_CHANGE", level = AuditLevel.L2, resourceType = "USER",
            resourceId = "#actor.id().toString()",
            ownerId = "#actor.id()",
            detail = "{}")
    @Transactional
    public void changePassword(ChangePasswordRequest request) {
        UserRow user = actorProvider.currentUser();
        if (!passwordHasher.matches(request.oldPassword(), user.getPasswordHash())) {
            Actor actor = new Actor(user.getId(), user.getUsername(), user.getRole());
            throw new DeniedException(ErrorCode.INVALID_CREDENTIALS, "invalid username or password",
                    new Denial(actor, AuditLevel.L3, "PASSWORD_CHANGE_FAILED", "USER",
                            user.getId().toString(), user.getId(), false,
                            ErrorCode.INVALID_CREDENTIALS.code(), Map.of()));
        }
        PasswordHasher.validatePolicy(user.getUsername(), request.newPassword());
        userMapper.updatePassword(user.getId(), passwordHasher.hash(request.newPassword()), Instant.now(clock));
        String loginId = user.getId().toString();
        cn.dev33.satoken.stp.StpUtil.kickout(loginId);
    }

    @AuditLog(action = "LOGOUT", level = AuditLevel.L1, resourceType = "USER",
            resourceId = "#actor.id().toString()",
            ownerId = "#actor.id()",
            detail = "{'username': #actor.username()}")
    public void logout() {
        cn.dev33.satoken.stp.StpUtil.logout();
    }
}
