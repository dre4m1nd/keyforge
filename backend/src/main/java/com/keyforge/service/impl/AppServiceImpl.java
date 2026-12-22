/**
 * 接入应用、凭证与密钥授权管理服务实现。
 */
package com.keyforge.service.impl;

import com.keyforge.annotation.AuditLog;
import com.keyforge.service.AppService;
import com.keyforge.pojo.entity.AppCredentialRow;
import com.keyforge.pojo.entity.AppRow;
import com.keyforge.mapper.AppCredentialMapper;
import com.keyforge.mapper.AppGrantMapper;
import com.keyforge.mapper.AppMapper;
import com.keyforge.pojo.vo.AppVO;
import com.keyforge.pojo.request.CreateAppRequest;
import com.keyforge.pojo.request.CreateCredentialRequest;
import com.keyforge.pojo.response.CredentialSecretResponse;
import com.keyforge.pojo.vo.CredentialVO;
import com.keyforge.pojo.request.GrantRequest;
import com.keyforge.pojo.vo.GrantVO;
import com.keyforge.pojo.request.UpdateAppRequest;
import com.keyforge.pojo.request.UpdateCredentialRequest;
import com.keyforge.pojo.enums.AuditLevel;
import com.keyforge.security.ActorProvider;
import com.keyforge.mapper.UserMapper;
import com.keyforge.pojo.entity.UserRow;
import com.keyforge.common.Actor;
import com.keyforge.common.ApiException;
import com.keyforge.common.Denial;
import com.keyforge.common.DeniedException;
import com.keyforge.common.ErrorCode;
import com.keyforge.mapper.KeyMapper;
import com.keyforge.pojo.entity.KeyRow;
import com.keyforge.pojo.response.KeyResponse;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AppServiceImpl implements AppService {

    private static final Set<String> ALL_PERMISSIONS = Set.of("ENCRYPT", "DECRYPT", "SIGN", "VERIFY");
    private static final SecureRandom RANDOM = new SecureRandom();

    private final AppMapper appMapper;
    private final AppCredentialMapper credentialMapper;
    private final AppGrantMapper grantMapper;
    private final KeyMapper keyMapper;
    private final UserMapper userMapper;
    private final ActorProvider actorProvider;
    private final Clock clock;

    public AppServiceImpl(AppMapper appMapper, AppCredentialMapper credentialMapper, AppGrantMapper grantMapper,
                      KeyMapper keyMapper, UserMapper userMapper, ActorProvider actorProvider, Clock clock) {
        this.appMapper = appMapper;
        this.credentialMapper = credentialMapper;
        this.grantMapper = grantMapper;
        this.keyMapper = keyMapper;
        this.userMapper = userMapper;
        this.actorProvider = actorProvider;
        this.clock = clock;
    }

    public List<AppVO> list() {
        Actor actor = actorProvider.current();
        if (!Set.of("USER", "ADMIN", "AUDITOR").contains(actor.role())) {
            throw new DeniedException(ErrorCode.FORBIDDEN_ROLE, ErrorCode.FORBIDDEN_ROLE.defaultDetail(),
                    new Denial(actor, AuditLevel.L4, "APP_LIST", "APP", null, null, false,
                            ErrorCode.FORBIDDEN_ROLE.code(), Map.of()));
        }
        UUID ownerFilter = "USER".equals(actor.role()) ? actor.id() : null;
        return appMapper.list(ownerFilter).stream().map(this::toVO).toList();
    }

    @AuditLog(action = "APP_CREATE", level = AuditLevel.L2, resourceType = "APP",
            resourceId = "#result.id().toString()",
            ownerId = "#result.ownerId()",
            detail = "{'name': #result.name()}")
    @Transactional
    public AppVO create(CreateAppRequest request) {
        Actor actor = actorProvider.current();
        requireUserOrAdmin(actor, "APP_CREATE", null);
        String name = validateName(request.name());
        String description = validateDescription(request.description());
        Instant now = Instant.now(clock);
        AppRow row = new AppRow();
        row.setId(UUID.randomUUID());
        row.setOwnerId(actor.id());
        row.setName(name);
        row.setDescription(description);
        row.setState("ACTIVE");
        row.setCreatedAt(now);
        row.setUpdatedAt(now);
        try {
            appMapper.insert(row);
        } catch (DuplicateKeyException e) {
            throw new ApiException(ErrorCode.INVALID_STATE, "app name already exists for this owner");
        }
        return toVO(row);
    }

    @AuditLog(action = "APP_UPDATE", level = AuditLevel.L2, resourceType = "APP",
            resourceId = "#result.id().toString()",
            ownerId = "#result.ownerId()",
            adminOverride = "#audit.override(#actor, #result.ownerId())",
            detail = "{'name': #result.name(), 'state': #result.state()}")
    @Transactional
    public AppVO update(UUID appId, UpdateAppRequest request) {
        Actor actor = actorProvider.current();
        AppRow app = appMapper.lockById(appId);
        if (app == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        boolean override = requireManage(actor, app, "APP_UPDATE");
        if ("REVOKED".equals(app.getState())) {
            throw new ApiException(ErrorCode.INVALID_STATE, "revoked app cannot be updated");
        }
        String name = request.name() == null ? app.getName() : validateName(request.name());
        String description = request.description() == null ? app.getDescription()
                : validateDescription(request.description());
        String state = request.state() == null ? app.getState() : request.state();
        if (!Set.of("ACTIVE", "SUSPENDED").contains(state)) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "state must be ACTIVE or SUSPENDED");
        }
        app.setName(name);
        app.setDescription(description);
        app.setState(state);
        app.setUpdatedAt(Instant.now(clock));
        try {
            appMapper.update(app);
        } catch (DuplicateKeyException e) {
            throw new ApiException(ErrorCode.INVALID_STATE, "app name already exists for this owner");
        }
        return toVO(app);
    }

    @AuditLog(action = "APP_REVOKE", level = AuditLevel.L3, resourceType = "APP",
            resourceId = "#result.id().toString()",
            ownerId = "#result.ownerId()",
            adminOverride = "#audit.override(#actor, #result.ownerId())",
            detail = "{'name': #result.name()}",
            condition = "#audit.appNotRevoked(#p0)")
    @Transactional
    public AppVO revoke(UUID appId) {
        Actor actor = actorProvider.current();
        AppRow app = appMapper.lockById(appId);
        if (app == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        boolean override = requireManage(actor, app, "APP_REVOKE");
        if ("REVOKED".equals(app.getState())) {
            return toVO(app);
        }
        Instant now = Instant.now(clock);
        app.setState("REVOKED");
        app.setUpdatedAt(now);
        appMapper.update(app);
        credentialMapper.revokeAllForApp(app.getId(), now);
        return toVO(app);
    }

    @AuditLog(action = "APP_CREDENTIAL_CREATE", level = AuditLevel.L2, resourceType = "APP_CREDENTIAL",
            resourceId = "#result.credential().id().toString()",
            ownerId = "#audit.appOwner(#p0)",
            detail = "{'appId': #p0.toString(), 'accessKeyId': #result.credential().accessKeyId(), "
                    + "'secretHint': #result.credential().secretHint()}")
    @Transactional
    public CredentialSecretResponse createCredential(UUID appId, CreateCredentialRequest request) {
        Actor actor = actorProvider.current();
        AppRow app = appMapper.lockById(appId);
        if (app == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        requireOwner(actor, app, "APP_CREDENTIAL_CREATE");
        if (!"ACTIVE".equals(app.getState())) {
            throw new ApiException(ErrorCode.INVALID_STATE, "app must be ACTIVE to create credentials");
        }
        long activeCount = credentialMapper.listByAppId(appId).stream()
                .filter(row -> "ACTIVE".equals(row.getState())).count();
        if (activeCount >= 2) {
            throw new ApiException(ErrorCode.INVALID_STATE, "at most 2 active credentials per app");
        }
        String note = validateNote(request == null ? null : request.note());
        String accessKeyId = "ak_" + randomHex(12);
        String secret = randomToken(32);
        String token = "kf_" + accessKeyId + "." + secret;
        Instant now = Instant.now(clock);
        AppCredentialRow row = new AppCredentialRow();
        row.setId(UUID.randomUUID());
        row.setAppId(appId);
        row.setAccessKeyId(accessKeyId);
        row.setSecretHash(AppAccessServiceImpl.secretHash(accessKeyId, secret));
        row.setSecretHint(secret.substring(secret.length() - 4));
        row.setState("ACTIVE");
        row.setNote(note);
        row.setCreatedAt(now);
        credentialMapper.insert(row);
        return new CredentialSecretResponse(toCredentialVO(row), token);
    }

    @AuditLog(action = "APP_CREDENTIAL_UPDATE", level = AuditLevel.L2, resourceType = "APP_CREDENTIAL",
            resourceId = "#result.id().toString()",
            ownerId = "#audit.appOwner(#p0)",
            adminOverride = "#audit.override(#actor, #audit.appOwner(#p0))",
            detail = "{'appId': #p0.toString(), 'accessKeyId': #result.accessKeyId()}")
    @Transactional
    public CredentialVO updateCredentialNote(UUID appId, UUID credentialId,
                                               UpdateCredentialRequest request) {
        Actor actor = actorProvider.current();
        AppRow app = appMapper.lockById(appId);
        if (app == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        boolean override = requireManage(actor, app, "APP_CREDENTIAL_UPDATE");
        if ("REVOKED".equals(app.getState())) {
            throw new ApiException(ErrorCode.INVALID_STATE, "revoked app cannot be updated");
        }
        AppCredentialRow row = credentialMapper.findById(credentialId);
        if (row == null || !appId.equals(row.getAppId())) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        if (!"ACTIVE".equals(row.getState())) {
            throw new ApiException(ErrorCode.INVALID_STATE, "revoked credential cannot be updated");
        }
        String note = validateNote(request == null ? null : request.note());
        credentialMapper.updateNote(credentialId, note);
        row.setNote(note);
        return toCredentialVO(row);
    }

    @AuditLog(action = "APP_CREDENTIAL_REVOKE", level = AuditLevel.L2, resourceType = "APP_CREDENTIAL",
            resourceId = "#result.id().toString()",
            ownerId = "#audit.appOwner(#p0)",
            adminOverride = "#audit.override(#actor, #audit.appOwner(#p0))",
            detail = "{'appId': #p0.toString(), 'accessKeyId': #result.accessKeyId()}",
            condition = "#audit.credentialActive(#p0, #p1)")
    @Transactional
    public CredentialVO revokeCredential(UUID appId, UUID credentialId) {
        Actor actor = actorProvider.current();
        AppRow app = appMapper.lockById(appId);
        if (app == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        boolean override = requireManage(actor, app, "APP_CREDENTIAL_REVOKE");
        AppCredentialRow row = credentialMapper.findById(credentialId);
        if (row == null || !appId.equals(row.getAppId())) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        if ("ACTIVE".equals(row.getState())) {
            Instant now = Instant.now(clock);
            credentialMapper.revoke(credentialId, now);
            row.setState("REVOKED");
            row.setRevokedAt(now);
        }
        return toCredentialVO(row);
    }

    @AuditLog(action = "APP_GRANT", level = AuditLevel.L2, resourceType = "APP",
            resourceId = "#result.id().toString()",
            ownerId = "#result.ownerId()",
            detail = "{'appId': #p0.toString(), 'keyId': #p1.toString(), "
                    + "'permissions': #audit.permissions(#p0, #p1)}")
    @Transactional
    public AppVO putGrant(UUID appId, UUID keyId, GrantRequest request) {
        Actor actor = actorProvider.current();
        AppRow app = appMapper.lockById(appId);
        if (app == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        requireOwner(actor, app, "APP_GRANT");
        if ("REVOKED".equals(app.getState())) {
            throw new ApiException(ErrorCode.INVALID_STATE, "revoked app cannot be granted keys");
        }
        KeyRow key = keyMapper.findById(keyId);
        if (key == null || !key.getOwnerId().equals(app.getOwnerId())) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        if (!"ACTIVE".equals(key.getState())) {
            throw new ApiException(ErrorCode.INVALID_STATE, "key must be ACTIVE to grant");
        }
        List<String> permissions = validatePermissions(request.permissions(), key);
        Instant now = Instant.now(clock);
        grantMapper.upsert(appId, keyId, String.join(",", permissions), now);
        return toVO(app);
    }

    @AuditLog(action = "APP_GRANT_REVOKE", level = AuditLevel.L2, resourceType = "APP",
            resourceId = "#result.id().toString()",
            ownerId = "#result.ownerId()",
            detail = "{'appId': #p0.toString(), 'keyId': #p1.toString()}")
    @Transactional
    public AppVO deleteGrant(UUID appId, UUID keyId) {
        Actor actor = actorProvider.current();
        AppRow app = appMapper.lockById(appId);
        if (app == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        requireOwner(actor, app, "APP_GRANT_REVOKE");
        if (grantMapper.findPermissions(appId, keyId) == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        grantMapper.delete(appId, keyId);
        return toVO(app);
    }

    private AppVO toVO(AppRow app) {
        UserRow owner = userMapper.findById(app.getOwnerId());
        List<GrantVO> grants = grantMapper.listByAppId(app.getId()).stream()
                .map(row -> new GrantVO(row.getKeyId(), row.getKeyName(), row.getKeyAlgorithm(),
                        parseList(row.getPermissions()), row.getCreatedAt()))
                .toList();
        List<CredentialVO> credentials = credentialMapper.listByAppId(app.getId()).stream()
                .map(AppServiceImpl::toCredentialVO).toList();
        return new AppVO(app.getId(), app.getOwnerId(), owner == null ? null : owner.getUsername(),
                app.getName(), app.getDescription(), app.getState(), grants, credentials,
                app.getCreatedAt(), app.getUpdatedAt());
    }

    private static CredentialVO toCredentialVO(AppCredentialRow row) {
        return new CredentialVO(row.getId(), row.getAccessKeyId(), row.getSecretHint(), row.getState(),
                row.getNote(), row.getLastUsedAt(), row.getCreatedAt(), row.getRevokedAt());
    }

    private static List<String> validatePermissions(List<String> requested, KeyRow key) {
        if (requested == null || requested.isEmpty()) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "permissions must not be empty");
        }
        Set<String> allowedForType = Set.copyOf(KeyResponse.purposes(key.getPurposes()));
        LinkedHashSet<String> normalized = new LinkedHashSet<>();
        for (String permission : requested) {
            String value = permission == null ? "" : permission.trim().toUpperCase();
            if (!ALL_PERMISSIONS.contains(value)) {
                throw new ApiException(ErrorCode.INVALID_REQUEST, "unknown permission: " + permission);
            }
            if (!allowedForType.contains(value)) {
                throw new ApiException(ErrorCode.INVALID_REQUEST,
                        "permissions must be a subset of key purposes");
            }
            normalized.add(value);
        }
        return new ArrayList<>(normalized);
    }

    private static List<String> parseList(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        return java.util.Arrays.stream(value.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    private void requireUserOrAdmin(Actor actor, String action, UUID appId) {
        if (!"USER".equals(actor.role()) && !"ADMIN".equals(actor.role())) {
            throw new DeniedException(ErrorCode.FORBIDDEN_ROLE, ErrorCode.FORBIDDEN_ROLE.defaultDetail(),
                    new Denial(actor, AuditLevel.L4, action, "APP", appId == null ? null : appId.toString(),
                            actor.id(), false, ErrorCode.FORBIDDEN_ROLE.code(), Map.of()));
        }
    }

    private void requireOwner(Actor actor, AppRow app, String action) {
        if (("ADMIN".equals(actor.role()) || "USER".equals(actor.role()))
                && app.getOwnerId().equals(actor.id())) {
            return;
        }
        if ("USER".equals(actor.role())) {
            throw new DeniedException(ErrorCode.NOT_FOUND, ErrorCode.NOT_FOUND.defaultDetail(),
                    new Denial(actor, AuditLevel.L4, action, "APP", app.getId().toString(),
                            app.getOwnerId(), false, ErrorCode.NOT_FOUND.code(), Map.of()));
        }
        throw new DeniedException(ErrorCode.FORBIDDEN_ROLE, ErrorCode.FORBIDDEN_ROLE.defaultDetail(),
                new Denial(actor, AuditLevel.L4, action, "APP", app.getId().toString(),
                        app.getOwnerId(), false, ErrorCode.FORBIDDEN_ROLE.code(), Map.of()));
    }

    private boolean requireManage(Actor actor, AppRow app, String action) {
        if ("ADMIN".equals(actor.role())) {
            return !app.getOwnerId().equals(actor.id());
        }
        if ("USER".equals(actor.role()) && app.getOwnerId().equals(actor.id())) {
            return false;
        }
        if ("USER".equals(actor.role())) {
            throw new DeniedException(ErrorCode.NOT_FOUND, ErrorCode.NOT_FOUND.defaultDetail(),
                    new Denial(actor, AuditLevel.L4, action, "APP", app.getId().toString(),
                            app.getOwnerId(), false, ErrorCode.NOT_FOUND.code(), Map.of()));
        }
        throw new DeniedException(ErrorCode.FORBIDDEN_ROLE, ErrorCode.FORBIDDEN_ROLE.defaultDetail(),
                new Denial(actor, AuditLevel.L4, action, "APP", app.getId().toString(),
                        app.getOwnerId(), false, ErrorCode.FORBIDDEN_ROLE.code(), Map.of()));
    }

    private static String validateName(String value) {
        String name = value == null ? "" : value.trim();
        if (name.isEmpty() || name.length() > 64) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "app name must be 1-64 characters");
        }
        return name;
    }

    private static String validateDescription(String value) {
        if (value == null) {
            return null;
        }
        String description = value.trim();
        if (description.length() > 200) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "description must be at most 200 characters");
        }
        return description.isEmpty() ? null : description;
    }

    private static String validateNote(String value) {
        if (value == null) {
            return null;
        }
        String note = value.trim();
        if (note.length() > 200) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "credential note must be at most 200 characters");
        }
        return note.isEmpty() ? null : note;
    }

    private static String randomHex(int bytes) {
        byte[] raw = new byte[bytes];
        RANDOM.nextBytes(raw);
        StringBuilder out = new StringBuilder(bytes * 2);
        for (byte value : raw) {
            out.append(Character.forDigit((value >> 4) & 0xF, 16));
            out.append(Character.forDigit(value & 0xF, 16));
        }
        return out.toString();
    }

    private static String randomToken(int bytes) {
        byte[] raw = new byte[bytes];
        RANDOM.nextBytes(raw);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
    }
}
