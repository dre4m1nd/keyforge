/**
 * 管理员用户管理服务实现。
 */
package com.keyforge.service.impl;

import com.keyforge.annotation.AuditLog;
import com.keyforge.service.UserAdminService;
import com.keyforge.pojo.enums.AuditLevelEnum;
import com.keyforge.pojo.enums.ErrorCodeEnum;
import com.keyforge.security.PasswordHasher;
import com.keyforge.mapper.UserMapper;
import com.keyforge.pojo.entity.UserDO;
import com.keyforge.pojo.vo.UserVO;
import com.keyforge.common.PageResponse;
import com.keyforge.common.exception.ApiException;
import com.keyforge.config.properties.KeyForgeProperties;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserAdminServiceImpl implements UserAdminService {

    private static final Pattern USERNAME = Pattern.compile("^[A-Za-z0-9._-]{3,32}$");

    private final UserMapper userMapper;
    private final PasswordHasher passwordHasher;
    private final KeyForgeProperties properties;
    private final Clock clock;

    public UserAdminServiceImpl(UserMapper userMapper, PasswordHasher passwordHasher,
                            KeyForgeProperties properties, Clock clock) {
        this.userMapper = userMapper;
        this.passwordHasher = passwordHasher;
        this.properties = properties;
        this.clock = clock;
    }

    public PageResponse<UserVO> listUsers(String role, String state, int page, int size) {
        int safeSize = Math.max(1, Math.min(size, 200));
        int safePage = Math.max(0, page);
        long total = userMapper.countUsers(trimToNull(role), trimToNull(state));
        var items = userMapper.listPage(trimToNull(role), trimToNull(state), safeSize,
                        (long) safePage * safeSize)
                .stream().map(UserVOMapper::from).toList();
        return new PageResponse<>(items, safePage, safeSize, total);
    }

    @AuditLog(action = "ACCOUNT_CREATE", level = AuditLevelEnum.L2, resourceType = "USER",
            resourceId = "#result.id().toString()",
            ownerId = "#result.id()",
            detail = "{'username': #result.username(), 'role': #result.role()}")
    @Transactional
    public UserVO createStaffUser(com.keyforge.pojo.request.CreateStaffRequest request) {
        if (!"AUDITOR".equals(request.role())) {
            throw new ApiException(ErrorCodeEnum.INVALID_REQUEST,
                    "only AUDITOR accounts can be created here; users self-register");
        }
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
        user.setRole("AUDITOR");
        user.setState("ACTIVE");
        user.setMustChangePassword(true);
        user.setFailedAttempts(0);
        user.setQuotaLimit(properties.defaultUserQuota());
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

    @AuditLog(action = "ACCOUNT_BAN", level = AuditLevelEnum.L3, resourceType = "USER",
            resourceId = "#p0.toString()",
            ownerId = "#p0",
            adminOverride = "#audit.isAdminOverride(#actor, #p0)",
            detail = "{'username': #result.username(), 'reason': #p1.trim()}")
    @Transactional
    public UserVO banUser(UUID userId, String reason) {
        if (reason == null || reason.trim().length() < 4 || reason.length() > 200) {
            throw new ApiException(ErrorCodeEnum.INVALID_REQUEST, "reason must be 4-200 characters");
        }
        UserDO target = requireExistingUser(userId);
        if ("ADMIN".equals(target.getRole())) {
            throw new ApiException(ErrorCodeEnum.FORBIDDEN_ROLE, "administrator accounts cannot be banned");
        }
        if ("BANNED".equals(target.getState())) {
            throw new ApiException(ErrorCodeEnum.INVALID_STATE);
        }
        Instant now = Instant.now(clock);
        userMapper.updateBanState(userId, "BANNED", now, reason.trim(), now);
        cn.dev33.satoken.stp.StpUtil.logout(userId.toString());
        return UserVOMapper.from(userMapper.getById(userId));
    }

    @AuditLog(action = "ACCOUNT_UNBAN", level = AuditLevelEnum.L3, resourceType = "USER",
            resourceId = "#p0.toString()",
            ownerId = "#p0",
            adminOverride = "#audit.isAdminOverride(#actor, #p0)",
            detail = "{'username': #result.username()}")
    @Transactional
    public UserVO unbanUser(UUID userId) {
        UserDO target = requireExistingUser(userId);
        if (!"BANNED".equals(target.getState())) {
            throw new ApiException(ErrorCodeEnum.INVALID_STATE);
        }
        userMapper.updateBanState(userId, "ACTIVE", null, null, Instant.now(clock));
        return UserVOMapper.from(userMapper.getById(userId));
    }

    @AuditLog(action = "USER_QUOTA_UPDATE", level = AuditLevelEnum.L3, resourceType = "USER",
            resourceId = "#p0.toString()",
            ownerId = "#p0",
            adminOverride = "#audit.isAdminOverride(#actor, #p0)",
            detail = "{'username': #result.username(), 'limit': #p1}")
    @Transactional
    public UserVO updateUserQuota(UUID userId, long limit) {
        UserDO target = requireExistingUser(userId);
        if ("ADMIN".equals(target.getRole())) {
            throw new ApiException(ErrorCodeEnum.FORBIDDEN_ROLE, "administrator quota cannot be changed");
        }
        userMapper.updateQuotaLimit(userId, limit, Instant.now(clock));
        return UserVOMapper.from(userMapper.getById(userId));
    }

    private UserDO requireExistingUser(UUID userId) {
        UserDO target = userMapper.getById(userId);
        if (target == null) {
            throw new ApiException(ErrorCodeEnum.NOT_FOUND);
        }
        return target;
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
