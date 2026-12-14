package com.keyforge.keymgmt;

import com.keyforge.algorithm.AlgorithmPolicyService;
import com.keyforge.audit.AuditLevel;
import com.keyforge.audit.AuditService;
import com.keyforge.auth.ActorProvider;
import com.keyforge.auth.UserMapper;
import com.keyforge.auth.UserRow;
import com.keyforge.common.Actor;
import com.keyforge.common.ApiException;
import com.keyforge.common.Denial;
import com.keyforge.common.DeniedException;
import com.keyforge.common.ErrorCode;
import com.keyforge.common.PageResponse;
import com.keyforge.config.KeyForgeProperties;
import com.keyforge.keymgmt.dto.CreateKeyRequest;
import com.keyforge.keymgmt.dto.KeyResponse;
import com.keyforge.keymgmt.dto.KeyVersionView;
import com.keyforge.keymgmt.dto.KeyView;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class KeyLifecycleService {

    private static final Set<String> SYMMETRIC_PURPOSES = Set.of("ENCRYPT", "DECRYPT");
    private static final Set<String> ASYMMETRIC_PURPOSES = Set.of("SIGN", "VERIFY");

    private final KeyMapper keyMapper;
    private final KeyVersionMapper versionMapper;
    private final KeyHierarchyService hierarchy;
    private final AlgorithmPolicyService algorithmPolicy;
    private final UserMapper userMapper;
    private final ActorProvider actorProvider;
    private final AuditService auditService;
    private final KeyForgeProperties properties;
    private final Clock clock;

    public KeyLifecycleService(KeyMapper keyMapper, KeyVersionMapper versionMapper,
                               KeyHierarchyService hierarchy, AlgorithmPolicyService algorithmPolicy,
                               UserMapper userMapper, ActorProvider actorProvider, AuditService auditService,
                               KeyForgeProperties properties, Clock clock) {
        this.keyMapper = keyMapper;
        this.versionMapper = versionMapper;
        this.hierarchy = hierarchy;
        this.algorithmPolicy = algorithmPolicy;
        this.userMapper = userMapper;
        this.actorProvider = actorProvider;
        this.auditService = auditService;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional
    public KeyResponse create(CreateKeyRequest request) {
        Actor actor = actorProvider.current();
        if (!"USER".equals(actor.role()) && !"ADMIN".equals(actor.role())) {
            throw new DeniedException(ErrorCode.FORBIDDEN_ROLE, ErrorCode.FORBIDDEN_ROLE.defaultDetail(),
                    new Denial(actor, AuditLevel.L4, "KEY_CREATE", "KEY", null, null, false,
                            ErrorCode.FORBIDDEN_ROLE.code(), Map.of()));
        }
        validate(request);
        if (!algorithmPolicy.isEnabled(request.algorithm())) {
            throw new ApiException(ErrorCode.ALGORITHM_DISABLED);
        }
        UUID keyId = UUID.randomUUID();
        String type = request.type();
        String algorithm = request.algorithm();
        int algId = "SYMMETRIC".equals(type) ? KeyHierarchyService.ALG_SM4_GCM_128 : KeyHierarchyService.ALG_SM2;
        int kekVersion = hierarchy.ensureKek();
        KeyHierarchyService.GeneratedMaterial material = hierarchy.generate(type);
        KeyHierarchyService.WrappedMaterial wrapped;
        try {
            wrapped = hierarchy.wrap(keyId, 1, type, algId, material.privateMaterial(), kekVersion);
        } finally {
            Arrays.fill(material.privateMaterial(), (byte) 0);
        }

        Instant now = Instant.now(clock);
        long cap = Math.max(1, properties.defaultKeyQuotaCap());
        long limit = Math.min(Math.max(0, properties.defaultKeyQuota()), cap);
        KeyRow key = new KeyRow();
        key.setId(keyId);
        key.setName(request.name());
        key.setType(type);
        key.setAlgorithm(algorithm);
        key.setPurposes(String.join(",", request.purposes()));
        key.setState("ACTIVE");
        key.setOwnerId(actor.id());
        key.setActiveVersion(1);
        key.setQuotaLimit(limit);
        key.setQuotaCap(cap);
        key.setQuotaUsed(0);
        key.setCreatedAt(now);
        key.setUpdatedAt(now);
        try {
            keyMapper.insert(key);
        } catch (DuplicateKeyException e) {
            throw new ApiException(ErrorCode.INVALID_STATE, "key name already exists for this owner");
        }

        KeyVersionRow version = new KeyVersionRow();
        version.setKeyId(keyId);
        version.setVersion(1);
        version.setWrappedMaterial(wrapped.blob());
        version.setWrapKekVersion(wrapped.kekVersion());
        version.setPublicMaterial(material.publicMaterial());
        version.setCreatedAt(now);
        versionMapper.insert(version);

        auditService.record(actor, AuditLevel.L2, "KEY_CREATE", "KEY", keyId.toString(), actor.id(), false,
                "SUCCESS", null, Map.of("name", key.getName(), "type", type, "algorithm", algorithm,
                        "quotaLimit", limit, "quotaCap", cap));
        return new KeyResponse(toView(key));
    }

    public PageResponse<KeyView> list(String state, String type, UUID ownerId, int page, int size) {
        Actor actor = actorProvider.current();
        UUID effectiveOwner = ownerId;
        if ("USER".equals(actor.role())) {
            effectiveOwner = actor.id();
        }
        int safeSize = Math.max(1, Math.min(size, 200));
        int safePage = Math.max(0, page);
        String safeState = blankToNull(state);
        String safeType = blankToNull(type);
        long total = keyMapper.countAll(safeState, safeType, effectiveOwner);
        var items = keyMapper.pageAll(safeState, safeType, effectiveOwner, safeSize,
                        (long) safePage * safeSize)
                .stream().map(this::toView).toList();
        return new PageResponse<>(items, safePage, safeSize, total);
    }

    public List<KeyVersionView> versions(UUID keyId) {
        Actor actor = actorProvider.current();
        KeyRow key = requireKey(keyId);
        requireRead(actor, key, "KEY_VERSIONS_READ");
        return versionMapper.list(keyId).stream()
                .map(row -> new KeyVersionView(row.getVersion(), row.getVersion() == key.getActiveVersion(),
                        row.getWrappedMaterial() != null, row.getCreatedAt()))
                .toList();
    }

    @Transactional
    public KeyResponse rotate(UUID keyId) {
        Actor actor = actorProvider.current();
        KeyRow key = keyMapper.lockById(keyId);
        if (key == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        boolean override = requireManage(actor, key, "KEY_ROTATE");
        if (!"ACTIVE".equals(key.getState())) {
            throw new ApiException(ErrorCode.INVALID_STATE);
        }
        int newVersion = versionMapper.maxVersion(keyId) + 1;
        int algId = "SYMMETRIC".equals(key.getType())
                ? KeyHierarchyService.ALG_SM4_GCM_128 : KeyHierarchyService.ALG_SM2;
        int kekVersion = hierarchy.ensureKek();
        KeyHierarchyService.GeneratedMaterial material = hierarchy.generate(key.getType());
        KeyHierarchyService.WrappedMaterial wrapped;
        try {
            wrapped = hierarchy.wrap(keyId, newVersion, key.getType(), algId, material.privateMaterial(),
                    kekVersion);
        } finally {
            Arrays.fill(material.privateMaterial(), (byte) 0);
        }
        Instant now = Instant.now(clock);
        KeyVersionRow version = new KeyVersionRow();
        version.setKeyId(keyId);
        version.setVersion(newVersion);
        version.setWrappedMaterial(wrapped.blob());
        version.setWrapKekVersion(wrapped.kekVersion());
        version.setPublicMaterial(material.publicMaterial());
        version.setCreatedAt(now);
        versionMapper.insert(version);
        keyMapper.updateActiveVersion(keyId, newVersion, now);
        audit(actor, override, AuditLevel.L2, "KEY_ROTATE", keyId, key.getOwnerId(),
                Map.of("version", newVersion));
        return response(keyId);
    }

    @Transactional
    public KeyResponse rollback(UUID keyId, int version, String reason) {
        Actor actor = actorProvider.current();
        KeyRow key = keyMapper.lockById(keyId);
        if (key == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        boolean override = requireManage(actor, key, "KEY_ROLLBACK");
        if (!"ACTIVE".equals(key.getState())) {
            throw new ApiException(ErrorCode.INVALID_STATE);
        }
        KeyVersionRow target = versionMapper.find(keyId, version);
        if (target == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        if (target.getWrappedMaterial() == null) {
            throw new ApiException(ErrorCode.INVALID_STATE, "key version has no material");
        }
        keyMapper.updateActiveVersion(keyId, version, Instant.now(clock));
        audit(actor, override, AuditLevel.L2, "KEY_ROLLBACK", keyId, key.getOwnerId(),
                Map.of("version", version, "reason", reason == null ? "" : reason));
        return response(keyId);
    }

    @Transactional
    public KeyResponse revoke(UUID keyId, String reason) {
        requireReason(reason);
        Actor actor = actorProvider.current();
        KeyRow key = keyMapper.lockById(keyId);
        if (key == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        boolean override = requireManage(actor, key, "KEY_REVOKE");
        if (!"ACTIVE".equals(key.getState())) {
            throw new ApiException(ErrorCode.INVALID_STATE);
        }
        keyMapper.updateState(keyId, "REVOKED", Instant.now(clock));
        audit(actor, override, AuditLevel.L3, "KEY_REVOKE", keyId, key.getOwnerId(),
                Map.of("reason", reason.trim()));
        return response(keyId);
    }

    @Transactional
    public KeyResponse destroy(UUID keyId, String reason, String confirmName) {
        requireReason(reason);
        Actor actor = actorProvider.current();
        KeyRow key = keyMapper.lockById(keyId);
        if (key == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        boolean override = requireManage(actor, key, "KEY_DESTROY");
        if (!"ACTIVE".equals(key.getState()) && !"REVOKED".equals(key.getState())) {
            throw new ApiException(ErrorCode.INVALID_STATE);
        }
        if (!key.getName().equals(confirmName)) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "confirmName does not match key name");
        }
        versionMapper.clearMaterials(keyId);
        keyMapper.updateState(keyId, "DESTROYED", Instant.now(clock));
        audit(actor, override, AuditLevel.L4, "KEY_DESTROY", keyId, key.getOwnerId(),
                Map.of("reason", reason.trim()));
        return response(keyId);
    }

    @Transactional
    public KeyResponse updateQuota(UUID keyId, Long limit, Long cap) {
        Actor actor = actorProvider.current();
        KeyRow key = keyMapper.lockById(keyId);
        if (key == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        boolean override = requireManage(actor, key, "KEY_QUOTA_UPDATE");
        boolean admin = "ADMIN".equals(actor.role());
        long effectiveCap = admin && cap != null ? cap : key.getQuotaCap();
        long effectiveLimit;
        if (limit != null) {
            effectiveLimit = limit;
        } else if (admin) {
            effectiveLimit = Math.min(key.getQuotaLimit(), effectiveCap);
        } else {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "limit is required");
        }
        if (!admin && cap != null) {
            throw new ApiException(ErrorCode.FORBIDDEN_ROLE, "only an administrator can change the cap");
        }
        if (effectiveLimit > effectiveCap) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "limit cannot exceed cap");
        }
        if (effectiveCap < 0 || effectiveLimit < 0) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "quota cannot be negative");
        }
        keyMapper.updateQuota(keyId, effectiveLimit, effectiveCap, Instant.now(clock));
        audit(actor, override, override ? AuditLevel.L3 : AuditLevel.L2, "KEY_QUOTA_UPDATE", keyId,
                key.getOwnerId(), Map.of("limit", effectiveLimit, "cap", effectiveCap));
        return response(keyId);
    }

    private KeyResponse response(UUID keyId) {
        return new KeyResponse(toView(keyMapper.findById(keyId)));
    }

    private KeyRow requireKey(UUID keyId) {
        KeyRow key = keyMapper.findById(keyId);
        if (key == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        return key;
    }

    private void requireRead(Actor actor, KeyRow key, String action) {
        if ("AUDITOR".equals(actor.role()) || "ADMIN".equals(actor.role())) {
            return;
        }
        if ("USER".equals(actor.role()) && key.getOwnerId().equals(actor.id())) {
            return;
        }
        throw denied(actor, action, key, ErrorCode.NOT_FOUND, AuditLevel.L4, Map.of());
    }

    /**
     * @return true when an administrator is acting on a key owned by someone else
     */
    private boolean requireManage(Actor actor, KeyRow key, String action) {
        if ("ADMIN".equals(actor.role())) {
            return !key.getOwnerId().equals(actor.id());
        }
        if ("USER".equals(actor.role()) && key.getOwnerId().equals(actor.id())) {
            return false;
        }
        if ("USER".equals(actor.role())) {
            throw denied(actor, action, key, ErrorCode.NOT_FOUND, AuditLevel.L4, Map.of());
        }
        throw denied(actor, action, key, ErrorCode.FORBIDDEN_ROLE, AuditLevel.L4, Map.of());
    }

    private DeniedException denied(Actor actor, String action, KeyRow key, ErrorCode code, AuditLevel level,
                                   Map<String, Object> detail) {
        return new DeniedException(code, code.defaultDetail(),
                new Denial(actor, level, action, "KEY", key.getId().toString(), key.getOwnerId(),
                        false, code.code(), detail));
    }

    private void audit(Actor actor, boolean override, AuditLevel base, String action, UUID keyId,
                       UUID ownerId, Map<String, Object> detail) {
        AuditLevel level = override ? AuditLevel.max(base, AuditLevel.L3) : base;
        auditService.record(actor, level, action, "KEY", keyId.toString(), ownerId, override, "SUCCESS", null,
                detail);
    }

    private KeyView toView(KeyRow row) {
        UserRow owner = userMapper.findById(row.getOwnerId());
        boolean ownerBanned = owner != null && !"ACTIVE".equals(owner.getState());
        boolean algorithmDisabled = !algorithmPolicy.isEnabled(row.getAlgorithm());
        boolean frozen = ownerBanned || algorithmDisabled;
        String reason = ownerBanned ? "OWNER_BANNED" : algorithmDisabled ? "ALGORITHM_DISABLED" : null;
        return KeyResponse.of(row, frozen, reason).key();
    }

    private static void validate(CreateKeyRequest request) {
        if (request.name() == null || request.name().isBlank() || request.name().length() > 64) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "key name must be 1-64 characters");
        }
        boolean symmetric = "SYMMETRIC".equals(request.type());
        boolean asymmetric = "ASYMMETRIC".equals(request.type());
        if (!symmetric && !asymmetric) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "key type must be SYMMETRIC or ASYMMETRIC");
        }
        if (symmetric && !"SM4-GCM".equals(request.algorithm())) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "symmetric algorithm must be SM4-GCM");
        }
        if (asymmetric && !"SM2".equals(request.algorithm())) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "asymmetric algorithm must be SM2");
        }
        Set<String> allowed = symmetric ? SYMMETRIC_PURPOSES : ASYMMETRIC_PURPOSES;
        if (request.purposes() == null || request.purposes().isEmpty()
                || !allowed.containsAll(request.purposes())) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "purposes do not match key type");
        }
    }

    private static void requireReason(String reason) {
        if (reason == null || reason.trim().length() < 4 || reason.length() > 200) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "reason must be 4-200 characters");
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
