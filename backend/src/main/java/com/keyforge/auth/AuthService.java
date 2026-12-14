package com.keyforge.auth;

import com.keyforge.audit.AuditLevel;
import com.keyforge.audit.AuditService;
import com.keyforge.auth.dto.ChangePasswordRequest;
import com.keyforge.auth.dto.LoginResponse;
import com.keyforge.auth.dto.RegisterRequest;
import com.keyforge.auth.dto.UserView;
import com.keyforge.auth.dto.UserViewMapper;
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
public class AuthService {

    private static final Pattern USERNAME = Pattern.compile("^[A-Za-z0-9._-]{3,32}$");

    private final UserMapper userMapper;
    private final PasswordHasher passwordHasher;
    private final ActorProvider actorProvider;
    private final AuditService auditService;
    private final Clock clock;
    private final int maxFailures;
    private final Duration lockDuration;
    private final long sessionSeconds;
    private final long defaultUserQuota;

    public AuthService(UserMapper userMapper, PasswordHasher passwordHasher, ActorProvider actorProvider,
                       AuditService auditService, Clock clock, KeyForgeProperties properties) {
        this.userMapper = userMapper;
        this.passwordHasher = passwordHasher;
        this.actorProvider = actorProvider;
        this.auditService = auditService;
        this.clock = clock;
        this.maxFailures = properties.loginMaxFailures();
        this.lockDuration = properties.loginLockDuration();
        this.sessionSeconds = properties.sessionTimeout().toSeconds();
        this.defaultUserQuota = properties.defaultUserQuota();
    }

    @Transactional
    public UserView register(RegisterRequest request) {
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
        auditService.record(new Actor(user.getId(), user.getUsername(), user.getRole()), AuditLevel.L2,
                "USER_REGISTER", "USER", user.getId().toString(), user.getId(), false, "SUCCESS", null,
                Map.of("username", user.getUsername(), "quotaLimit", defaultUserQuota));
        return UserViewMapper.from(user);
    }

    public LoginResponse login(String username, String password) {
        UserRow user = userMapper.findByUsername(username);
        Instant now = Instant.now(clock);
        if (user == null) {
            passwordHasher.verifyDummy(password);
            auditService.recordDenied(null, AuditLevel.L3, "LOGIN_FAILED", "USER", null, null, false,
                    ErrorCode.INVALID_CREDENTIALS.code(), Map.of("username", username));
            throw new ApiException(ErrorCode.INVALID_CREDENTIALS, "invalid username or password");
        }
        if (!"ACTIVE".equals(user.getState())) {
            auditService.recordDenied(null, AuditLevel.L3, "LOGIN_FAILED", "USER", user.getId().toString(),
                    user.getId(), false, ErrorCode.ACCOUNT_LOCKED.code(),
                    Map.of("username", username, "state", user.getState()));
            throw new ApiException(ErrorCode.ACCOUNT_LOCKED, "account is locked, disabled or banned");
        }
        if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(now)) {
            auditService.recordDenied(null, AuditLevel.L3, "LOGIN_FAILED", "USER", user.getId().toString(),
                    user.getId(), false, ErrorCode.ACCOUNT_LOCKED.code(),
                    Map.of("username", username, "state", "LOCKED"));
            throw new ApiException(ErrorCode.ACCOUNT_LOCKED, "account is locked, disabled or banned");
        }
        if (!passwordHasher.matches(password, user.getPasswordHash())) {
            userMapper.incrementFailure(user.getId(), maxFailures, now.plus(lockDuration), now);
            UserRow updated = userMapper.findById(user.getId());
            boolean locked = updated != null && updated.getFailedAttempts() >= maxFailures;
            auditService.recordDenied(null, locked ? AuditLevel.L4 : AuditLevel.L3, "LOGIN_FAILED", "USER",
                    user.getId().toString(), user.getId(), false,
                    locked ? ErrorCode.ACCOUNT_LOCKED.code() : ErrorCode.INVALID_CREDENTIALS.code(),
                    Map.of("username", username, "locked", locked));
            throw new ApiException(locked ? ErrorCode.ACCOUNT_LOCKED : ErrorCode.INVALID_CREDENTIALS,
                    locked ? "account is locked, disabled or banned" : "invalid username or password");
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
        auditService.record(new Actor(user.getId(), user.getUsername(), user.getRole()), AuditLevel.L1,
                "LOGIN_SUCCESS", "USER", user.getId().toString(), user.getId(), false, "SUCCESS", null,
                Map.of("username", user.getUsername()));
        return new LoginResponse(token, "Bearer", sessionSeconds, view);
    }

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
        auditService.record(new Actor(user.getId(), user.getUsername(), user.getRole()), AuditLevel.L2,
                "PASSWORD_CHANGE", "USER", loginId, user.getId(), false, "SUCCESS", null, Map.of());
    }

    public void logout() {
        Actor actor = actorProvider.current();
        cn.dev33.satoken.stp.StpUtil.logout();
        auditService.record(actor, AuditLevel.L1, "LOGOUT", "USER",
                actor.id() == null ? null : actor.id().toString(), actor.id(), false, "SUCCESS", null,
                Map.of("username", actor.username()));
    }
}
