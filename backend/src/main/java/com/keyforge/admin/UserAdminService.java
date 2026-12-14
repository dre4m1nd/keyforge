package com.keyforge.admin;

import com.keyforge.audit.AuditLevel;
import com.keyforge.audit.AuditService;
import com.keyforge.auth.ActorProvider;
import com.keyforge.auth.PasswordHasher;
import com.keyforge.auth.UserMapper;
import com.keyforge.auth.UserRow;
import com.keyforge.auth.dto.UserView;
import com.keyforge.auth.dto.UserViewMapper;
import com.keyforge.common.Actor;
import com.keyforge.common.ApiException;
import com.keyforge.common.ErrorCode;
import com.keyforge.common.PageResponse;
import com.keyforge.config.KeyForgeProperties;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserAdminService {

    private static final Pattern USERNAME = Pattern.compile("^[A-Za-z0-9._-]{3,32}$");

    private final UserMapper userMapper;
    private final PasswordHasher passwordHasher;
    private final ActorProvider actorProvider;
    private final AuditService auditService;
    private final KeyForgeProperties properties;
    private final Clock clock;

    public UserAdminService(UserMapper userMapper, PasswordHasher passwordHasher,
                            ActorProvider actorProvider, AuditService auditService,
                            KeyForgeProperties properties, Clock clock) {
        this.userMapper = userMapper;
        this.passwordHasher = passwordHasher;
        this.actorProvider = actorProvider;
        this.auditService = auditService;
        this.properties = properties;
        this.clock = clock;
    }

    public PageResponse<UserView> list(String role, String state, int page, int size) {
        int safeSize = Math.max(1, Math.min(size, 200));
        int safePage = Math.max(0, page);
        long total = userMapper.count(blankToNull(role), blankToNull(state));
        var items = userMapper.page(blankToNull(role), blankToNull(state), safeSize,
                        (long) safePage * safeSize)
                .stream().map(UserViewMapper::from).toList();
        return new PageResponse<>(items, safePage, safeSize, total);
    }

    @Transactional
    public UserView createStaff(com.keyforge.admin.dto.CreateStaffRequest request) {
        if (!"AUDITOR".equals(request.role())) {
            throw new ApiException(ErrorCode.INVALID_REQUEST,
                    "only AUDITOR accounts can be created here; users self-register");
        }
        if (request.username() == null || !USERNAME.matcher(request.username()).matches()) {
            throw new ApiException(ErrorCode.INVALID_REQUEST,
                    "username must be 3-32 characters of letters, digits, dot, dash or underscore");
        }
        PasswordHasher.validatePolicy(request.username(), request.password());
        if (userMapper.findByUsername(request.username()) != null) {
            throw new ApiException(ErrorCode.ACCOUNT_EXISTS);
        }
        Actor actor = actorProvider.current();
        Instant now = Instant.now(clock);
        UserRow user = new UserRow();
        user.setId(UUID.randomUUID());
        user.setUsername(request.username());
        user.setPasswordHash(passwordHasher.hash(request.password()));
        user.setRole("AUDITOR");
        user.setState("ACTIVE");
        user.setMustChangePassword(true);
        user.setFailedAttempts(0);
        user.setQuotaLimit(properties.defaultUserQuota());
        user.setQuotaUsed(0);
        user.setCreatedAt(now);
        user.setUpdatedAt(now);
        try {
            userMapper.insert(user);
        } catch (DuplicateKeyException e) {
            throw new ApiException(ErrorCode.ACCOUNT_EXISTS);
        }
        auditService.record(actor, AuditLevel.L2, "ACCOUNT_CREATE", "USER", user.getId().toString(),
                user.getId(), false, "SUCCESS", null,
                Map.of("username", user.getUsername(), "role", user.getRole()));
        return UserViewMapper.from(user);
    }

    @Transactional
    public UserView ban(UUID userId, String reason) {
        if (reason == null || reason.trim().length() < 4 || reason.length() > 200) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "reason must be 4-200 characters");
        }
        Actor actor = actorProvider.current();
        UserRow target = requireUser(userId);
        if ("ADMIN".equals(target.getRole())) {
            throw new ApiException(ErrorCode.FORBIDDEN_ROLE, "administrator accounts cannot be banned");
        }
        if ("BANNED".equals(target.getState())) {
            throw new ApiException(ErrorCode.INVALID_STATE);
        }
        Instant now = Instant.now(clock);
        userMapper.updateBanState(userId, "BANNED", now, reason.trim(), now);
        cn.dev33.satoken.stp.StpUtil.logout(userId.toString());
        auditService.record(actor, AuditLevel.L3, "ACCOUNT_BAN", "USER", userId.toString(), userId,
                !actor.id().equals(userId), "SUCCESS", null,
                Map.of("username", target.getUsername(), "reason", reason.trim()));
        return UserViewMapper.from(userMapper.findById(userId));
    }

    @Transactional
    public UserView unban(UUID userId) {
        Actor actor = actorProvider.current();
        UserRow target = requireUser(userId);
        if (!"BANNED".equals(target.getState())) {
            throw new ApiException(ErrorCode.INVALID_STATE);
        }
        userMapper.updateBanState(userId, "ACTIVE", null, null, Instant.now(clock));
        auditService.record(actor, AuditLevel.L3, "ACCOUNT_UNBAN", "USER", userId.toString(), userId,
                !actor.id().equals(userId), "SUCCESS", null, Map.of("username", target.getUsername()));
        return UserViewMapper.from(userMapper.findById(userId));
    }

    @Transactional
    public UserView setQuota(UUID userId, long limit) {
        Actor actor = actorProvider.current();
        UserRow target = requireUser(userId);
        if ("ADMIN".equals(target.getRole())) {
            throw new ApiException(ErrorCode.FORBIDDEN_ROLE, "administrator quota cannot be changed");
        }
        userMapper.updateQuotaLimit(userId, limit, Instant.now(clock));
        auditService.record(actor, AuditLevel.L3, "USER_QUOTA_UPDATE", "USER", userId.toString(), userId,
                !actor.id().equals(userId), "SUCCESS", null,
                Map.of("username", target.getUsername(), "limit", limit));
        return UserViewMapper.from(userMapper.findById(userId));
    }

    private UserRow requireUser(UUID userId) {
        UserRow target = userMapper.findById(userId);
        if (target == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        return target;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
