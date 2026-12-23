/**
 * 认证与账户会话服务实现。
 */
package com.keyforge.service.impl;

import com.keyforge.annotation.AuditLog;
import com.keyforge.service.AuthService;
import com.keyforge.pojo.entity.UserDO;
import com.keyforge.mapper.UserMapper;
import com.keyforge.security.ActorProvider;
import com.keyforge.security.PasswordHasher;
import com.keyforge.pojo.enums.AuditLevelEnum;
import com.keyforge.pojo.enums.ErrorCodeEnum;
import com.keyforge.pojo.request.ChangePasswordRequest;
import com.keyforge.pojo.response.LoginResponse;
import com.keyforge.pojo.request.RegisterRequest;
import com.keyforge.pojo.vo.UserVO;
import com.keyforge.common.Actor;
import com.keyforge.common.Denial;
import com.keyforge.common.exception.ApiException;
import com.keyforge.common.exception.DeniedException;
import com.keyforge.config.properties.KeyForgeProperties;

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

    @AuditLog(action = "USER_REGISTER", level = AuditLevelEnum.L2, resourceType = "USER",
            resourceId = "#result.id().toString()",
            ownerId = "#result.id()",
            actor = "#audit.toUserActor(#result)",
            detail = "{'username': #result.username(), 'quotaLimit': #result.quotaLimit()}")
    @Transactional
    public UserVO registerUser(RegisterRequest request) {
        if (request.username() == null || !USERNAME.matcher(request.username()).matches()) {
            throw new ApiException(ErrorCodeEnum.INVALID_REQUEST,
                    "username must be 3-32 characters of letters, digits, dot, dash or underscore");
        }
        PasswordHasher.validatePasswordPolicy(request.username(), request.password());
        if (userMapper.getByUsername(request.username()) != null) {
            throw new ApiException(ErrorCodeEnum.ACCOUNT_EXISTS);
        }
        Instant now = Instant.now(clock);
        UserDO user = new UserDO();
        user.setId(UUID.randomUUID());
        user.setUsername(request.username());
        user.setPasswordHash(passwordHasher.hashPassword(request.password()));
        user.setRole("USER");
        user.setState("ACTIVE");
        user.setMustChangePassword(false);
        user.setFailedAttempts(0);
        user.setQuotaLimit(defaultUserQuota);
        user.setQuotaUsed(0);
        user.setCreatedAt(now);
        user.setUpdatedAt(now);
        try {
            userMapper.insertUser(user);
        } catch (DuplicateKeyException e) {
            throw new ApiException(ErrorCodeEnum.ACCOUNT_EXISTS);
        }
        return UserVOMapper.from(user);
    }

    @AuditLog(action = "LOGIN_SUCCESS", level = AuditLevelEnum.L1, resourceType = "USER",
            resourceId = "#result.user().id().toString()",
            ownerId = "#result.user().id()",
            actor = "#audit.toUserActor(#result.user())",
            detail = "{'username': #result.user().username()}")
    public LoginResponse loginUser(String username, String password) {
        UserDO user = userMapper.getByUsername(username);
        Instant now = Instant.now(clock);
        if (user == null) {
            passwordHasher.verifyDummyPassword(password);
            throw new DeniedException(ErrorCodeEnum.INVALID_CREDENTIALS, "invalid username or password",
                    new Denial(null, AuditLevelEnum.L3, "LOGIN_FAILED", "USER", null, null, false,
                            ErrorCodeEnum.INVALID_CREDENTIALS.code(), Map.of("username", username)));
        }
        if (!"ACTIVE".equals(user.getState())) {
            throw new DeniedException(ErrorCodeEnum.ACCOUNT_LOCKED, "account is locked, disabled or banned",
                    new Denial(null, AuditLevelEnum.L3, "LOGIN_FAILED", "USER", user.getId().toString(),
                            user.getId(), false, ErrorCodeEnum.ACCOUNT_LOCKED.code(),
                            Map.of("username", username, "state", user.getState())));
        }
        if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(now)) {
            throw new DeniedException(ErrorCodeEnum.ACCOUNT_LOCKED, "account is locked, disabled or banned",
                    new Denial(null, AuditLevelEnum.L3, "LOGIN_FAILED", "USER", user.getId().toString(),
                            user.getId(), false, ErrorCodeEnum.ACCOUNT_LOCKED.code(),
                            Map.of("username", username, "state", "LOCKED")));
        }
        if (!passwordHasher.matchesPassword(password, user.getPasswordHash())) {
            userMapper.incrementFailedAttempts(user.getId(), maxFailures, now.plus(lockDuration), now);
            UserDO updated = userMapper.getById(user.getId());
            boolean locked = updated != null && updated.getFailedAttempts() >= maxFailures;
            throw new DeniedException(locked ? ErrorCodeEnum.ACCOUNT_LOCKED : ErrorCodeEnum.INVALID_CREDENTIALS,
                    locked ? "account is locked, disabled or banned" : "invalid username or password",
                    new Denial(null, locked ? AuditLevelEnum.L4 : AuditLevelEnum.L3, "LOGIN_FAILED", "USER",
                            user.getId().toString(), user.getId(), false,
                            locked ? ErrorCodeEnum.ACCOUNT_LOCKED.code() : ErrorCodeEnum.INVALID_CREDENTIALS.code(),
                            Map.of("username", username, "locked", locked)));
        }
        if (user.getFailedAttempts() > 0 || user.getLockedUntil() != null) {
            userMapper.resetFailedAttempts(user.getId(), now);
            user = userMapper.getById(user.getId());
        }

        cn.dev33.satoken.stp.StpUtil.login(user.getId().toString());
        String token = cn.dev33.satoken.stp.StpUtil.getTokenValue();
        UserVO userVO = UserVOMapper.from(user);
        if (user.isMustChangePassword()) {
            throw new ApiException(ErrorCodeEnum.PASSWORD_CHANGE_REQUIRED,
                    "password change required before using the service", token,
                    Map.of("token", token, "user", userVO));
        }
        return new LoginResponse(token, "Bearer", sessionSeconds, userVO);
    }

    @AuditLog(action = "PASSWORD_CHANGE", level = AuditLevelEnum.L2, resourceType = "USER",
            resourceId = "#actor.id().toString()",
            ownerId = "#actor.id()",
            detail = "{}")
    @Transactional
    public void changeUserPassword(ChangePasswordRequest request) {
        UserDO user = actorProvider.getCurrentUser();
        if (!passwordHasher.matchesPassword(request.oldPassword(), user.getPasswordHash())) {
            Actor actor = new Actor(user.getId(), user.getUsername(), user.getRole());
            throw new DeniedException(ErrorCodeEnum.INVALID_CREDENTIALS, "invalid username or password",
                    new Denial(actor, AuditLevelEnum.L3, "PASSWORD_CHANGE_FAILED", "USER",
                            user.getId().toString(), user.getId(), false,
                            ErrorCodeEnum.INVALID_CREDENTIALS.code(), Map.of()));
        }
        PasswordHasher.validatePasswordPolicy(user.getUsername(), request.newPassword());
        userMapper.updatePassword(user.getId(), passwordHasher.hashPassword(request.newPassword()), Instant.now(clock));
        String loginId = user.getId().toString();
        cn.dev33.satoken.stp.StpUtil.kickout(loginId);
    }

    @AuditLog(action = "LOGOUT", level = AuditLevelEnum.L1, resourceType = "USER",
            resourceId = "#actor.id().toString()",
            ownerId = "#actor.id()",
            detail = "{'username': #actor.username()}")
    public void logoutUser() {
        cn.dev33.satoken.stp.StpUtil.logout();
    }
}
