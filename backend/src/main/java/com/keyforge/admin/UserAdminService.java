package com.keyforge.admin;

import com.keyforge.admin.dto.CreateUserRequest;
import com.keyforge.admin.dto.PatchUserRequest;
import com.keyforge.audit.AuditService;
import com.keyforge.auth.ActorProvider;
import com.keyforge.auth.PasswordHasher;
import com.keyforge.auth.UserMapper;
import com.keyforge.auth.UserRow;
import com.keyforge.auth.dto.UserView;
import com.keyforge.auth.dto.UserViewMapper;
import com.keyforge.common.ApiException;
import com.keyforge.common.ErrorCode;
import com.keyforge.common.PageResponse;
import com.keyforge.keymgmt.KeyMapper;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserAdminService {

    private static final Set<String> CREATE_ROLES = Set.of("USER", "AUDITOR");
    private static final Set<String> ALL_ROLES = Set.of("ADMIN", "USER", "AUDITOR");
    private static final Set<String> STATES = Set.of("ACTIVE", "LOCKED", "DISABLED");

    private final UserMapper userMapper;
    private final KeyMapper keyMapper;
    private final PasswordHasher passwordHasher;
    private final ActorProvider actorProvider;
    private final AuditService auditService;
    private final Clock clock;

    public UserAdminService(UserMapper userMapper, KeyMapper keyMapper, PasswordHasher passwordHasher,
                            ActorProvider actorProvider, AuditService auditService, Clock clock) {
        this.userMapper = userMapper;
        this.keyMapper = keyMapper;
        this.passwordHasher = passwordHasher;
        this.actorProvider = actorProvider;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Transactional
    public UserView create(CreateUserRequest request) {
        String role = request.role();
        if (!CREATE_ROLES.contains(role)) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "role must be USER or AUDITOR");
        }
        PasswordHasher.validatePolicy(request.username(), request.initialPassword());
        Instant now = Instant.now(clock);
        UserRow row = new UserRow();
        row.setId(UUID.randomUUID());
        row.setUsername(request.username());
        row.setPasswordHash(passwordHasher.hash(request.initialPassword()));
        row.setRole(role);
        row.setState("ACTIVE");
        row.setMustChangePassword(true);
        row.setFailedAttempts(0);
        row.setCreatedAt(now);
        row.setUpdatedAt(now);
        try {
            userMapper.insert(row);
        } catch (DuplicateKeyException e) {
            throw new ApiException(ErrorCode.INVALID_STATE, "username already exists");
        }
        UserView view = UserViewMapper.from(row);
        auditService.record(actorProvider.current(), "USER_CREATE", "USER", row.getId().toString(),
                "SUCCESS", null, Map.of("username", row.getUsername(), "role", role));
        return view;
    }

    @Transactional
    public UserView patch(UUID id, PatchUserRequest request) {
        UserRow row = userMapper.findById(id);
        if (row == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        String role = request.role();
        String state = request.state();
        if (role != null && !ALL_ROLES.contains(role)) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "unknown role");
        }
        if (state != null && !STATES.contains(state)) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "unknown account state");
        }
        Instant now = Instant.now(clock);
        userMapper.updateRoleState(id, role, state, now);
        if ("ACTIVE".equals(state)) {
            userMapper.resetFailures(id, now);
        }
        cn.dev33.satoken.stp.StpUtil.kickout(id.toString());
        UserRow updated = userMapper.findById(id);
        auditService.record(actorProvider.current(), "USER_UPDATE", "USER", id.toString(), "SUCCESS", null,
                Map.of("username", row.getUsername(), "role", String.valueOf(role),
                        "state", String.valueOf(state)));
        return UserViewMapper.from(updated);
    }

    @Transactional
    public void resetPassword(UUID id, String newPassword) {
        UserRow row = userMapper.findById(id);
        if (row == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        PasswordHasher.validatePolicy(row.getUsername(), newPassword);
        Instant now = Instant.now(clock);
        userMapper.resetPassword(id, passwordHasher.hash(newPassword), now);
        cn.dev33.satoken.stp.StpUtil.kickout(id.toString());
        auditService.record(actorProvider.current(), "USER_RESET_PASSWORD", "USER", id.toString(), "SUCCESS",
                null, Map.of("username", row.getUsername()));
    }

    public PageResponse<UserView> list(int page, int size) {
        int safeSize = Math.max(1, Math.min(size, 200));
        int safePage = Math.max(0, page);
        List<UserView> items = userMapper.page(safeSize, (long) safePage * safeSize).stream()
                .map(UserViewMapper::from)
                .toList();
        return new PageResponse<>(items, safePage, safeSize, userMapper.count());
    }

    public Map<String, Object> system() {
        Map<String, Object> users = new LinkedHashMap<>();
        users.put("total", userMapper.count());
        users.put("admins", userMapper.countByRole("ADMIN"));
        users.put("operators", userMapper.countByRole("USER"));
        users.put("auditors", userMapper.countByRole("AUDITOR"));
        Map<String, Object> keys = new LinkedHashMap<>();
        keys.put("total", keyMapper.countAll(null, null));
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("version", "1.0.0");
        body.put("users", users);
        body.put("keys", keys);
        body.put("audit", auditService.checkpoint());
        return body;
    }
}
