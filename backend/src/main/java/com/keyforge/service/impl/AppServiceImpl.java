/**
 * 接入应用、凭证与密钥授权管理服务实现。
 */
package com.keyforge.service.impl;

import com.keyforge.annotation.AuditLog;
import com.keyforge.service.AppService;
import com.keyforge.pojo.entity.AppCredentialDO;
import com.keyforge.pojo.entity.AppDO;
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
import com.keyforge.pojo.enums.AuditLevelEnum;
import com.keyforge.pojo.enums.ErrorCodeEnum;
import com.keyforge.security.ActorProvider;
import com.keyforge.mapper.UserMapper;
import com.keyforge.pojo.entity.UserDO;
import com.keyforge.common.Actor;
import com.keyforge.common.Denial;
import com.keyforge.common.exception.ApiException;
import com.keyforge.common.exception.DeniedException;
import com.keyforge.mapper.KeyMapper;
import com.keyforge.pojo.entity.KeyDO;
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

    public List<AppVO> listApps() {
        Actor actor = actorProvider.getCurrentActor();
        if (!Set.of("USER", "ADMIN", "AUDITOR").contains(actor.role())) {
            throw new DeniedException(ErrorCodeEnum.FORBIDDEN_ROLE, ErrorCodeEnum.FORBIDDEN_ROLE.defaultDetail(),
                    new Denial(actor, AuditLevelEnum.L4, "APP_LIST", "APP", null, null, false,
                            ErrorCodeEnum.FORBIDDEN_ROLE.code(), Map.of()));
        }
        UUID ownerFilter = "USER".equals(actor.role()) ? actor.id() : null;
        return appMapper.listByOwnerId(ownerFilter).stream().map(this::toAppVO).toList();
    }

    @AuditLog(action = "APP_CREATE", level = AuditLevelEnum.L2, resourceType = "APP",
            resourceId = "#result.id().toString()",
            ownerId = "#result.ownerId()",
            detail = "{'name': #result.name()}")
    @Transactional
    public AppVO createApp(CreateAppRequest request) {
        Actor actor = actorProvider.getCurrentActor();
        requireUserOrAdminRole(actor, "APP_CREATE", null);
        String name = validateAppName(request.name());
        String description = validateAppDescription(request.description());
        Instant now = Instant.now(clock);
        AppDO row = new AppDO();
        row.setId(UUID.randomUUID());
        row.setOwnerId(actor.id());
        row.setName(name);
        row.setDescription(description);
        row.setState("ACTIVE");
        row.setCreatedAt(now);
        row.setUpdatedAt(now);
        try {
            appMapper.insertApp(row);
        } catch (DuplicateKeyException e) {
            throw new ApiException(ErrorCodeEnum.INVALID_STATE, "app name already exists for this owner");
        }
        return toAppVO(row);
    }

    @AuditLog(action = "APP_UPDATE", level = AuditLevelEnum.L2, resourceType = "APP",
            resourceId = "#result.id().toString()",
            ownerId = "#result.ownerId()",
            adminOverride = "#audit.isAdminOverride(#actor, #result.ownerId())",
            detail = "{'name': #result.name(), 'state': #result.state()}")
    @Transactional
    public AppVO updateApp(UUID appId, UpdateAppRequest request) {
        Actor actor = actorProvider.getCurrentActor();
        AppDO app = appMapper.getByIdForUpdate(appId);
        if (app == null) {
            throw new ApiException(ErrorCodeEnum.NOT_FOUND);
        }
        boolean override = requireAppManagePermission(actor, app, "APP_UPDATE");
        if ("REVOKED".equals(app.getState())) {
            throw new ApiException(ErrorCodeEnum.INVALID_STATE, "revoked app cannot be updated");
        }
        String name = request.name() == null ? app.getName() : validateAppName(request.name());
        String description = request.description() == null ? app.getDescription()
                : validateAppDescription(request.description());
        String state = request.state() == null ? app.getState() : request.state();
        if (!Set.of("ACTIVE", "SUSPENDED").contains(state)) {
            throw new ApiException(ErrorCodeEnum.INVALID_REQUEST, "state must be ACTIVE or SUSPENDED");
        }
        app.setName(name);
        app.setDescription(description);
        app.setState(state);
        app.setUpdatedAt(Instant.now(clock));
        try {
            appMapper.updateApp(app);
        } catch (DuplicateKeyException e) {
            throw new ApiException(ErrorCodeEnum.INVALID_STATE, "app name already exists for this owner");
        }
        return toAppVO(app);
    }

    @AuditLog(action = "APP_REVOKE", level = AuditLevelEnum.L3, resourceType = "APP",
            resourceId = "#result.id().toString()",
            ownerId = "#result.ownerId()",
            adminOverride = "#audit.isAdminOverride(#actor, #result.ownerId())",
            detail = "{'name': #result.name()}",
            condition = "#audit.isAppNotRevoked(#p0)")
    @Transactional
    public AppVO revokeApp(UUID appId) {
        Actor actor = actorProvider.getCurrentActor();
        AppDO app = appMapper.getByIdForUpdate(appId);
        if (app == null) {
            throw new ApiException(ErrorCodeEnum.NOT_FOUND);
        }
        boolean override = requireAppManagePermission(actor, app, "APP_REVOKE");
        if ("REVOKED".equals(app.getState())) {
            return toAppVO(app);
        }
        Instant now = Instant.now(clock);
        app.setState("REVOKED");
        app.setUpdatedAt(now);
        appMapper.updateApp(app);
        credentialMapper.revokeAllByAppId(app.getId(), now);
        return toAppVO(app);
    }

    @AuditLog(action = "APP_CREDENTIAL_CREATE", level = AuditLevelEnum.L2, resourceType = "APP_CREDENTIAL",
            resourceId = "#result.credential().id().toString()",
            ownerId = "#audit.findAppOwnerId(#p0)",
            detail = "{'appId': #p0.toString(), 'accessKeyId': #result.credential().accessKeyId(), "
                    + "'secretHint': #result.credential().secretHint()}")
    @Transactional
    public CredentialSecretResponse createAppCredential(UUID appId, CreateCredentialRequest request) {
        Actor actor = actorProvider.getCurrentActor();
        AppDO app = appMapper.getByIdForUpdate(appId);
        if (app == null) {
            throw new ApiException(ErrorCodeEnum.NOT_FOUND);
        }
        requireAppOwner(actor, app, "APP_CREDENTIAL_CREATE");
        if (!"ACTIVE".equals(app.getState())) {
            throw new ApiException(ErrorCodeEnum.INVALID_STATE, "app must be ACTIVE to create credentials");
        }
        long activeCount = credentialMapper.listByAppId(appId).stream()
                .filter(row -> "ACTIVE".equals(row.getState())).count();
        if (activeCount >= 2) {
            throw new ApiException(ErrorCodeEnum.INVALID_STATE, "at most 2 active credentials per app");
        }
        String note = validateCredentialNote(request == null ? null : request.note());
        String accessKeyId = "ak_" + generateRandomHex(12);
        String secret = generateRandomToken(32);
        String token = "kf_" + accessKeyId + "." + secret;
        Instant now = Instant.now(clock);
        AppCredentialDO row = new AppCredentialDO();
        row.setId(UUID.randomUUID());
        row.setAppId(appId);
        row.setAccessKeyId(accessKeyId);
        row.setSecretHash(AppAccessServiceImpl.hashSecret(accessKeyId, secret));
        row.setSecretHint(secret.substring(secret.length() - 4));
        row.setState("ACTIVE");
        row.setNote(note);
        row.setCreatedAt(now);
        credentialMapper.insertCredential(row);
        return new CredentialSecretResponse(toAppCredentialVO(row), token);
    }

    @AuditLog(action = "APP_CREDENTIAL_UPDATE", level = AuditLevelEnum.L2, resourceType = "APP_CREDENTIAL",
            resourceId = "#result.id().toString()",
            ownerId = "#audit.findAppOwnerId(#p0)",
            adminOverride = "#audit.isAdminOverride(#actor, #audit.findAppOwnerId(#p0))",
            detail = "{'appId': #p0.toString(), 'accessKeyId': #result.accessKeyId()}")
    @Transactional
    public CredentialVO updateAppCredentialNote(UUID appId, UUID credentialId,
                                               UpdateCredentialRequest request) {
        Actor actor = actorProvider.getCurrentActor();
        AppDO app = appMapper.getByIdForUpdate(appId);
        if (app == null) {
            throw new ApiException(ErrorCodeEnum.NOT_FOUND);
        }
        boolean override = requireAppManagePermission(actor, app, "APP_CREDENTIAL_UPDATE");
        if ("REVOKED".equals(app.getState())) {
            throw new ApiException(ErrorCodeEnum.INVALID_STATE, "revoked app cannot be updated");
        }
        AppCredentialDO row = credentialMapper.getById(credentialId);
        if (row == null || !appId.equals(row.getAppId())) {
            throw new ApiException(ErrorCodeEnum.NOT_FOUND);
        }
        if (!"ACTIVE".equals(row.getState())) {
            throw new ApiException(ErrorCodeEnum.INVALID_STATE, "revoked credential cannot be updated");
        }
        String note = validateCredentialNote(request == null ? null : request.note());
        credentialMapper.updateNote(credentialId, note);
        row.setNote(note);
        return toAppCredentialVO(row);
    }

    @AuditLog(action = "APP_CREDENTIAL_REVOKE", level = AuditLevelEnum.L2, resourceType = "APP_CREDENTIAL",
            resourceId = "#result.id().toString()",
            ownerId = "#audit.findAppOwnerId(#p0)",
            adminOverride = "#audit.isAdminOverride(#actor, #audit.findAppOwnerId(#p0))",
            detail = "{'appId': #p0.toString(), 'accessKeyId': #result.accessKeyId()}",
            condition = "#audit.isCredentialActive(#p0, #p1)")
    @Transactional
    public CredentialVO revokeAppCredential(UUID appId, UUID credentialId) {
        Actor actor = actorProvider.getCurrentActor();
        AppDO app = appMapper.getByIdForUpdate(appId);
        if (app == null) {
            throw new ApiException(ErrorCodeEnum.NOT_FOUND);
        }
        boolean override = requireAppManagePermission(actor, app, "APP_CREDENTIAL_REVOKE");
        AppCredentialDO row = credentialMapper.getById(credentialId);
        if (row == null || !appId.equals(row.getAppId())) {
            throw new ApiException(ErrorCodeEnum.NOT_FOUND);
        }
        if ("ACTIVE".equals(row.getState())) {
            Instant now = Instant.now(clock);
            credentialMapper.revokeCredential(credentialId, now);
            row.setState("REVOKED");
            row.setRevokedAt(now);
        }
        return toAppCredentialVO(row);
    }

    @AuditLog(action = "APP_GRANT", level = AuditLevelEnum.L2, resourceType = "APP",
            resourceId = "#result.id().toString()",
            ownerId = "#result.ownerId()",
            detail = "{'appId': #p0.toString(), 'keyId': #p1.toString(), "
                    + "'permissions': #audit.findAppGrantPermissions(#p0, #p1)}")
    @Transactional
    public AppVO saveAppGrant(UUID appId, UUID keyId, GrantRequest request) {
        Actor actor = actorProvider.getCurrentActor();
        AppDO app = appMapper.getByIdForUpdate(appId);
        if (app == null) {
            throw new ApiException(ErrorCodeEnum.NOT_FOUND);
        }
        requireAppOwner(actor, app, "APP_GRANT");
        if ("REVOKED".equals(app.getState())) {
            throw new ApiException(ErrorCodeEnum.INVALID_STATE, "revoked app cannot be granted keys");
        }
        KeyDO key = keyMapper.getById(keyId);
        if (key == null || !key.getOwnerId().equals(app.getOwnerId())) {
            throw new ApiException(ErrorCodeEnum.NOT_FOUND);
        }
        if (!"ACTIVE".equals(key.getState())) {
            throw new ApiException(ErrorCodeEnum.INVALID_STATE, "key must be ACTIVE to grant");
        }
        List<String> permissions = validateGrantPermissions(request.permissions(), key);
        Instant now = Instant.now(clock);
        grantMapper.saveGrant(appId, keyId, String.join(",", permissions), now);
        return toAppVO(app);
    }

    @AuditLog(action = "APP_GRANT_REVOKE", level = AuditLevelEnum.L2, resourceType = "APP",
            resourceId = "#result.id().toString()",
            ownerId = "#result.ownerId()",
            detail = "{'appId': #p0.toString(), 'keyId': #p1.toString()}")
    @Transactional
    public AppVO deleteAppGrant(UUID appId, UUID keyId) {
        Actor actor = actorProvider.getCurrentActor();
        AppDO app = appMapper.getByIdForUpdate(appId);
        if (app == null) {
            throw new ApiException(ErrorCodeEnum.NOT_FOUND);
        }
        requireAppOwner(actor, app, "APP_GRANT_REVOKE");
        if (grantMapper.getPermissions(appId, keyId) == null) {
            throw new ApiException(ErrorCodeEnum.NOT_FOUND);
        }
        grantMapper.deleteGrant(appId, keyId);
        return toAppVO(app);
    }

    private AppVO toAppVO(AppDO app) {
        UserDO owner = userMapper.getById(app.getOwnerId());
        List<GrantVO> grants = grantMapper.listByAppId(app.getId()).stream()
                .map(row -> new GrantVO(row.getKeyId(), row.getKeyName(), row.getKeyAlgorithm(),
                        parseCommaSeparatedValues(row.getPermissions()), row.getCreatedAt()))
                .toList();
        List<CredentialVO> credentials = credentialMapper.listByAppId(app.getId()).stream()
                .map(AppServiceImpl::toAppCredentialVO).toList();
        return new AppVO(app.getId(), app.getOwnerId(), owner == null ? null : owner.getUsername(),
                app.getName(), app.getDescription(), app.getState(), grants, credentials,
                app.getCreatedAt(), app.getUpdatedAt());
    }

    private static CredentialVO toAppCredentialVO(AppCredentialDO row) {
        return new CredentialVO(row.getId(), row.getAccessKeyId(), row.getSecretHint(), row.getState(),
                row.getNote(), row.getLastUsedAt(), row.getCreatedAt(), row.getRevokedAt());
    }

    private static List<String> validateGrantPermissions(List<String> requested, KeyDO key) {
        if (requested == null || requested.isEmpty()) {
            throw new ApiException(ErrorCodeEnum.INVALID_REQUEST, "permissions must not be empty");
        }
        Set<String> allowedForType = Set.copyOf(KeyResponse.purposes(key.getPurposes()));
        LinkedHashSet<String> normalized = new LinkedHashSet<>();
        for (String permission : requested) {
            String value = permission == null ? "" : permission.trim().toUpperCase();
            if (!ALL_PERMISSIONS.contains(value)) {
                throw new ApiException(ErrorCodeEnum.INVALID_REQUEST, "unknown permission: " + permission);
            }
            if (!allowedForType.contains(value)) {
                throw new ApiException(ErrorCodeEnum.INVALID_REQUEST,
                        "permissions must be a subset of key purposes");
            }
            normalized.add(value);
        }
        return new ArrayList<>(normalized);
    }

    private static List<String> parseCommaSeparatedValues(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        return java.util.Arrays.stream(value.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    private void requireUserOrAdminRole(Actor actor, String action, UUID appId) {
        if (!"USER".equals(actor.role()) && !"ADMIN".equals(actor.role())) {
            throw new DeniedException(ErrorCodeEnum.FORBIDDEN_ROLE, ErrorCodeEnum.FORBIDDEN_ROLE.defaultDetail(),
                    new Denial(actor, AuditLevelEnum.L4, action, "APP", appId == null ? null : appId.toString(),
                            actor.id(), false, ErrorCodeEnum.FORBIDDEN_ROLE.code(), Map.of()));
        }
    }

    private void requireAppOwner(Actor actor, AppDO app, String action) {
        if (("ADMIN".equals(actor.role()) || "USER".equals(actor.role()))
                && app.getOwnerId().equals(actor.id())) {
            return;
        }
        if ("USER".equals(actor.role())) {
            throw new DeniedException(ErrorCodeEnum.NOT_FOUND, ErrorCodeEnum.NOT_FOUND.defaultDetail(),
                    new Denial(actor, AuditLevelEnum.L4, action, "APP", app.getId().toString(),
                            app.getOwnerId(), false, ErrorCodeEnum.NOT_FOUND.code(), Map.of()));
        }
        throw new DeniedException(ErrorCodeEnum.FORBIDDEN_ROLE, ErrorCodeEnum.FORBIDDEN_ROLE.defaultDetail(),
                new Denial(actor, AuditLevelEnum.L4, action, "APP", app.getId().toString(),
                        app.getOwnerId(), false, ErrorCodeEnum.FORBIDDEN_ROLE.code(), Map.of()));
    }

    private boolean requireAppManagePermission(Actor actor, AppDO app, String action) {
        if ("ADMIN".equals(actor.role())) {
            return !app.getOwnerId().equals(actor.id());
        }
        if ("USER".equals(actor.role()) && app.getOwnerId().equals(actor.id())) {
            return false;
        }
        if ("USER".equals(actor.role())) {
            throw new DeniedException(ErrorCodeEnum.NOT_FOUND, ErrorCodeEnum.NOT_FOUND.defaultDetail(),
                    new Denial(actor, AuditLevelEnum.L4, action, "APP", app.getId().toString(),
                            app.getOwnerId(), false, ErrorCodeEnum.NOT_FOUND.code(), Map.of()));
        }
        throw new DeniedException(ErrorCodeEnum.FORBIDDEN_ROLE, ErrorCodeEnum.FORBIDDEN_ROLE.defaultDetail(),
                new Denial(actor, AuditLevelEnum.L4, action, "APP", app.getId().toString(),
                        app.getOwnerId(), false, ErrorCodeEnum.FORBIDDEN_ROLE.code(), Map.of()));
    }

    private static String validateAppName(String value) {
        String name = value == null ? "" : value.trim();
        if (name.isEmpty() || name.length() > 64) {
            throw new ApiException(ErrorCodeEnum.INVALID_REQUEST, "app name must be 1-64 characters");
        }
        return name;
    }

    private static String validateAppDescription(String value) {
        if (value == null) {
            return null;
        }
        String description = value.trim();
        if (description.length() > 200) {
            throw new ApiException(ErrorCodeEnum.INVALID_REQUEST, "description must be at most 200 characters");
        }
        return description.isEmpty() ? null : description;
    }

    private static String validateCredentialNote(String value) {
        if (value == null) {
            return null;
        }
        String note = value.trim();
        if (note.length() > 200) {
            throw new ApiException(ErrorCodeEnum.INVALID_REQUEST, "credential note must be at most 200 characters");
        }
        return note.isEmpty() ? null : note;
    }

    private static String generateRandomHex(int bytes) {
        byte[] raw = new byte[bytes];
        RANDOM.nextBytes(raw);
        StringBuilder out = new StringBuilder(bytes * 2);
        for (byte value : raw) {
            out.append(Character.forDigit((value >> 4) & 0xF, 16));
            out.append(Character.forDigit(value & 0xF, 16));
        }
        return out.toString();
    }

    private static String generateRandomToken(int bytes) {
        byte[] raw = new byte[bytes];
        RANDOM.nextBytes(raw);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
    }
}
