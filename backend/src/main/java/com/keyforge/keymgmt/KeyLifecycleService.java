package com.keyforge.keymgmt;

import com.keyforge.audit.AuditService;
import com.keyforge.auditoutbox.AuditOutboxService;
import com.keyforge.auth.ActorProvider;
import com.keyforge.common.ApiException;
import com.keyforge.common.Actor;
import com.keyforge.common.ErrorCode;
import com.keyforge.common.PageResponse;
import com.keyforge.keymgmt.dto.AclEntryRequest;
import com.keyforge.keymgmt.dto.AclPatchRequest;
import com.keyforge.keymgmt.dto.AclRevokeRequest;
import com.keyforge.keymgmt.dto.AclView;
import com.keyforge.keymgmt.dto.CreateKeyRequest;
import com.keyforge.keymgmt.dto.KeyResponse;
import com.keyforge.keymgmt.dto.KeyVersionView;
import com.keyforge.keymgmt.dto.KeyView;
import com.keyforge.keymgmt.dto.QuotaRequest;
import com.keyforge.keymgmt.dto.UsageView;
import com.keyforge.policy.AccessPolicyService;
import com.keyforge.usage.KeyQuotaRow;
import com.keyforge.usage.QuotaService;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bouncycastle.crypto.digests.SM3Digest;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class KeyLifecycleService {

    private static final Set<String> SYMMETRIC_PURPOSES = Set.of("ENCRYPT", "DECRYPT");
    private static final Set<String> ASYMMETRIC_PURPOSES = Set.of("SIGN", "VERIFY");

    private final KeyMapper keyMapper;
    private final KeyVersionMapper versionMapper;
    private final KeyAclMapper aclMapper;
    private final KeyHierarchyService hierarchy;
    private final KeyMetaCache keyCache;
    private final QuotaService quotaService;
    private final AccessPolicyService accessPolicy;
    private final ActorProvider actorProvider;
    private final AuditService auditService;
    private final AuditOutboxService auditOutbox;
    private final Clock clock;

    public KeyLifecycleService(KeyMapper keyMapper, KeyVersionMapper versionMapper, KeyAclMapper aclMapper,
                               KeyHierarchyService hierarchy, KeyMetaCache keyCache, QuotaService quotaService,
                               AccessPolicyService accessPolicy, ActorProvider actorProvider,
                               AuditService auditService, AuditOutboxService auditOutbox, Clock clock) {
        this.keyMapper = keyMapper;
        this.versionMapper = versionMapper;
        this.aclMapper = aclMapper;
        this.hierarchy = hierarchy;
        this.keyCache = keyCache;
        this.quotaService = quotaService;
        this.accessPolicy = accessPolicy;
        this.actorProvider = actorProvider;
        this.auditService = auditService;
        this.clock = clock;
        this.auditOutbox = auditOutbox;
    }

    @Transactional(noRollbackFor = ApiException.class)
    public KeyResponse create(CreateKeyRequest request) {
        validate(request);
        Actor actor = actorProvider.current();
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
        KeyRow key = new KeyRow();
        key.setId(keyId);
        key.setName(request.name());
        key.setType(type);
        key.setAlgorithm(algorithm);
        key.setPurposes(String.join(",", request.purposes()));
        key.setState("ACTIVE");
        key.setOwnerId(actor.id());
        key.setActiveVersion(1);
        key.setRowVersion(0);
        key.setCreatedAt(now);
        key.setUpdatedAt(now);
        Map<String, Object> detail = Map.of("name", key.getName(), "type", type,
                "algorithm", algorithm, "version", 1);
        long auditSeq = auditService.intent(actor, "KEY_CREATE", "KEY", keyId.toString(), detail);
        try {
            keyMapper.insert(key);
        } catch (DuplicateKeyException e) {
            throw new ApiException(ErrorCode.INVALID_STATE, "key name already exists");
        }

        KeyVersionRow version = new KeyVersionRow();
        version.setKeyId(keyId);
        version.setVersion(1);
        version.setState("ACTIVE");
        version.setWrappedMaterial(wrapped.blob());
        version.setWrapNonce(wrapped.nonce());
        version.setWrapAlg(wrapped.algorithm());
        version.setWrapKekVersion(wrapped.kekVersion());
        version.setPublicMaterial(material.publicMaterial());
        version.setCreatedAt(now);
        version.setActivatedAt(now);
        versionMapper.insert(version);

        QuotaRequest quota = request.quota();
        quotaService.createQuota(keyId, quota == null ? null : quota.totalOps(),
                quota == null ? null : quota.windowOps(), quota == null ? null : quota.windowSeconds());

        List<AclEntryRequest> acl = request.acl() == null ? List.of() : request.acl();
        for (AclEntryRequest entry : acl) {
            KeyAclRow row = new KeyAclRow();
            row.setKeyId(keyId);
            row.setPrincipalType(entry.principalType() == null ? "USER" : entry.principalType());
            row.setPrincipalId(entry.principalId());
            row.setPermissions(String.join(",", entry.permissions()));
            row.setCreatedAt(now);
            aclMapper.upsert(row);
        }

        resultOrOutbox(actor, "KEY_CREATE", "KEY", keyId.toString(), auditSeq, "SUCCESS", null, detail);
        return KeyResponse.of(key, null);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public KeyResponse rotate(UUID keyId, String reason) {
        requireReason(reason);
        Actor actor = actorProvider.current();
        KeyRow key = keyMapper.lockById(keyId);
        if (key == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        if (!"ACTIVE".equals(key.getState())) {
            throw new ApiException(ErrorCode.INVALID_STATE);
        }
        int nextVersion = versionMapper.maxVersion(keyId) + 1;
        int algId = "SYMMETRIC".equals(key.getType())
                ? KeyHierarchyService.ALG_SM4_GCM_128 : KeyHierarchyService.ALG_SM2;
        Map<String, Object> detail = Map.of("reason", reason, "fromVersion", key.getActiveVersion(),
                "toVersion", nextVersion);
        long auditSeq = auditService.intent(actor, "KEY_ROTATE", "KEY", keyId.toString(), detail);
        int kekVersion = hierarchy.ensureKek();
        KeyHierarchyService.GeneratedMaterial material = hierarchy.generate(key.getType());
        KeyHierarchyService.WrappedMaterial wrapped;
        try {
            wrapped = hierarchy.wrap(keyId, nextVersion, key.getType(), algId, material.privateMaterial(),
                    kekVersion);
        } finally {
            Arrays.fill(material.privateMaterial(), (byte) 0);
        }
        Instant now = Instant.now(clock);
        KeyVersionRow version = new KeyVersionRow();
        version.setKeyId(keyId);
        version.setVersion(nextVersion);
        version.setState("ACTIVE");
        version.setWrappedMaterial(wrapped.blob());
        version.setWrapNonce(wrapped.nonce());
        version.setWrapAlg(wrapped.algorithm());
        version.setWrapKekVersion(wrapped.kekVersion());
        version.setPublicMaterial(material.publicMaterial());
        version.setCreatedAt(now);
        version.setActivatedAt(now);
        versionMapper.insert(version);
        versionMapper.deprecateOtherActive(keyId, nextVersion);
        keyMapper.updateLifecycle(keyId, "ACTIVE", nextVersion, now);
        resultOrOutbox(actor, "KEY_ROTATE", "KEY", keyId.toString(), auditSeq, "SUCCESS", null, detail);
        keyCache.evictAfterCommit(keyId);
        return KeyResponse.of(keyMapper.findById(keyId), null);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public KeyResponse activateVersion(UUID keyId, int version, String reason) {
        requireReason(reason);
        Actor actor = actorProvider.current();
        KeyRow key = keyMapper.lockById(keyId);
        if (key == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        if (!"ACTIVE".equals(key.getState())) {
            throw new ApiException(ErrorCode.INVALID_STATE);
        }
        KeyVersionRow target = versionMapper.find(keyId, version);
        if (target == null) {
            throw new ApiException(ErrorCode.VERSION_NOT_FOUND);
        }
        if ("RETIRED".equals(target.getState()) || "DESTROYED".equals(target.getState())) {
            throw new ApiException(ErrorCode.INVALID_STATE);
        }
        Map<String, Object> detail = Map.of("reason", reason, "fromVersion", key.getActiveVersion(),
                "toVersion", version);
        long auditSeq = auditService.intent(actor, "KEY_ACTIVATE", "KEY", keyId.toString(), detail);
        Instant now = Instant.now(clock);
        versionMapper.deprecateOtherActive(keyId, version);
        versionMapper.activate(keyId, version, now);
        keyMapper.updateLifecycle(keyId, "ACTIVE", version, now);
        resultOrOutbox(actor, "KEY_ACTIVATE", "KEY", keyId.toString(), auditSeq, "SUCCESS", null, detail);
        keyCache.evictAfterCommit(keyId);
        return KeyResponse.of(keyMapper.findById(keyId), null);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public KeyResponse revoke(UUID keyId, String reason) {
        requireReason(reason);
        Actor actor = actorProvider.current();
        KeyRow key = keyMapper.lockById(keyId);
        if (key == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        if (!"ACTIVE".equals(key.getState())) {
            throw new ApiException(ErrorCode.INVALID_STATE);
        }
        Map<String, Object> detail = Map.of("reason", reason, "keyVersion", key.getActiveVersion());
        long auditSeq = auditService.intent(actor, "KEY_REVOKE", "KEY", keyId.toString(), detail);
        Instant now = Instant.now(clock);
        versionMapper.retireAll(keyId);
        keyMapper.updateLifecycle(keyId, "REVOKED", key.getActiveVersion(), now);
        resultOrOutbox(actor, "KEY_REVOKE", "KEY", keyId.toString(), auditSeq, "SUCCESS", null, detail);
        keyCache.evictAfterCommit(keyId);
        return KeyResponse.of(keyMapper.findById(keyId), null);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public KeyResponse destroy(UUID keyId, String reason, String confirmName) {
        requireReason(reason);
        Actor actor = actorProvider.current();
        KeyRow key = keyMapper.lockById(keyId);
        if (key == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        if (!"ACTIVE".equals(key.getState()) && !"REVOKED".equals(key.getState())) {
            throw new ApiException(ErrorCode.INVALID_STATE);
        }
        if (!key.getName().equals(confirmName)) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "confirmName does not match key name");
        }
        Map<String, Object> detail = Map.of("reason", reason, "keyVersion", key.getActiveVersion());
        long auditSeq = auditService.intent(actor, "KEY_DESTROY", "KEY", keyId.toString(), detail);
        Instant now = Instant.now(clock);
        versionMapper.destroyAll(keyId);
        keyMapper.updateLifecycle(keyId, "DESTROYED", key.getActiveVersion(), now);
        resultOrOutbox(actor, "KEY_DESTROY", "KEY", keyId.toString(), auditSeq, "SUCCESS", null, detail);
        keyCache.evictAfterCommit(keyId);
        return KeyResponse.of(keyMapper.findById(keyId), null);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public void updateAcl(UUID keyId, AclPatchRequest patch) {
        Actor actor = actorProvider.current();
        KeyRow key = keyMapper.lockById(keyId);
        if (key == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        Set<String> allowed = "SYMMETRIC".equals(key.getType()) ? SYMMETRIC_PURPOSES : ASYMMETRIC_PURPOSES;
        Instant now = Instant.now(clock);
        int changed = 0;
        long auditSeq = auditService.intent(actor, "KEY_ACL_UPDATE", "KEY", keyId.toString(), Map.of());
        if (patch != null && patch.grants() != null) {
            for (AclEntryRequest entry : patch.grants()) {
                if (entry.principalId() == null || entry.permissions() == null || entry.permissions().isEmpty()
                        || !allowed.containsAll(entry.permissions())) {
                    throw new ApiException(ErrorCode.INVALID_REQUEST, "ACL grant is invalid");
                }
                KeyAclRow row = new KeyAclRow();
                row.setKeyId(keyId);
                row.setPrincipalType(entry.principalType() == null ? "USER" : entry.principalType());
                row.setPrincipalId(entry.principalId());
                row.setPermissions(String.join(",", entry.permissions()));
                row.setCreatedAt(now);
                aclMapper.upsert(row);
                changed++;
            }
        }
        if (patch != null && patch.revokes() != null) {
            for (AclRevokeRequest revoke : patch.revokes()) {
                if (revoke.principalId() == null) {
                    throw new ApiException(ErrorCode.INVALID_REQUEST, "ACL revoke is invalid");
                }
                changed += aclMapper.delete(keyId,
                        revoke.principalType() == null ? "USER" : revoke.principalType(), revoke.principalId());
            }
        }
        resultOrOutbox(actor, "KEY_ACL_UPDATE", "KEY", keyId.toString(), auditSeq, "SUCCESS", null,
                Map.of("changed", changed));
        keyCache.evictAfterCommit(keyId);
    }

    public List<KeyVersionView> versions(Actor actor, UUID keyId) {
        KeyRow key = loadKey(keyId);
        if (key == null || !accessPolicy.canSee(actor, key)) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        List<KeyVersionView> items = new ArrayList<>();
        for (KeyVersionRow row : versionMapper.listByKey(keyId)) {
            items.add(new KeyVersionView(row.getVersion(), row.getState(), row.getCreatedAt(),
                    row.getActivatedAt(), publicDigest(row.getPublicMaterial())));
        }
        return items;
    }

    public UsageView usage(Actor actor, UUID keyId) {
        KeyRow key = loadKey(keyId);
        if (key == null || !accessPolicy.canSee(actor, key)) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        KeyQuotaRow quota = quotaService.view(keyId);
        return new UsageView(keyId, quota.getTotalLimit(), quota.getWindowLimit(), quota.getWindowSeconds(),
                quota.getUsedTotal(), quota.getUsedWindow(), quota.getWindowStart());
    }

    public PageResponse<KeyView> list(Actor actor, String state, String type, int page, int size) {
        int safeSize = Math.max(1, Math.min(size, 200));
        int safePage = Math.max(0, page);
        long offset = (long) safePage * safeSize;
        List<KeyRow> rows;
        long total;
        if (accessPolicy.isAdminOrAuditor(actor)) {
            rows = keyMapper.pageAll(blankToNull(state), blankToNull(type), safeSize, offset);
            total = keyMapper.countAll(blankToNull(state), blankToNull(type));
        } else {
            rows = keyMapper.pageForPrincipal(actor.id(), blankToNull(state), blankToNull(type), safeSize, offset);
            total = keyMapper.countForPrincipal(actor.id(), blankToNull(state), blankToNull(type));
        }
        List<KeyView> items = rows.stream()
                .map(row -> KeyResponse.of(row, null).key())
                .toList();
        return new PageResponse<>(items, safePage, safeSize, total);
    }

    public KeyView get(Actor actor, UUID keyId) {
        KeyRow key = loadKey(keyId);
        if (key == null || !accessPolicy.canSee(actor, key)) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        List<AclView> acl = null;
        if (accessPolicy.isAdmin(actor)) {
            acl = new ArrayList<>();
            for (KeyAclRow row : aclMapper.listByKey(keyId)) {
                acl.add(new AclView(row.getPrincipalType(), row.getPrincipalId(),
                        Arrays.stream(row.getPermissions().split(",")).toList()));
            }
        }
        return KeyResponse.of(key, acl).key();
    }

    private KeyRow loadKey(UUID keyId) {
        KeyRow cached = keyCache.get(keyId);
        if (cached != null) {
            return cached;
        }
        KeyRow row = keyMapper.findById(keyId);
        if (row != null) {
            keyCache.put(row);
        }
        return row;
    }

    public KeyRow requireKey(UUID keyId) {
        KeyRow key = loadKey(keyId);
        if (key == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        return key;
    }

    public KeyVersionRow requireVersion(UUID keyId, int version) {
        KeyVersionRow row = versionMapper.find(keyId, version);
        if (row == null) {
            throw new ApiException(ErrorCode.VERSION_NOT_FOUND);
        }
        return row;
    }

    private void resultOrOutbox(Actor actor, String action, String resourceType, String resourceId,
                                long intentSeq, String outcome, String errorCode, Map<String, Object> detail) {
        try {
            auditService.result(actor, action, resourceType, resourceId, intentSeq, outcome, errorCode, detail);
        } catch (ApiException e) {
            if (e.errorCode() == ErrorCode.AUDIT_UNAVAILABLE) {
                auditOutbox.enqueueResult(actor, action, resourceType, resourceId, intentSeq, outcome,
                        errorCode, detail);
            }
            throw e;
        }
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
        if (request.quota() != null) {
            QuotaRequest quota = request.quota();
            if (value(quota.totalOps()) < 0 || value(quota.windowOps()) < 0
                    || (quota.windowSeconds() != null && quota.windowSeconds() < 1)) {
                throw new ApiException(ErrorCode.INVALID_REQUEST, "quota values must be non-negative");
            }
        }
        if (request.acl() != null) {
            for (AclEntryRequest entry : request.acl()) {
                if (entry.principalId() == null) {
                    throw new ApiException(ErrorCode.INVALID_REQUEST, "ACL principal is required");
                }
                if (entry.permissions() == null || entry.permissions().isEmpty()
                        || !allowed.containsAll(entry.permissions())) {
                    throw new ApiException(ErrorCode.INVALID_REQUEST, "ACL permissions do not match key type");
                }
            }
        }
    }

    private static void requireReason(String reason) {
        if (reason == null || reason.trim().length() < 4 || reason.length() > 200) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "reason must be 4-200 characters");
        }
    }

    private static String publicDigest(byte[] publicMaterial) {
        if (publicMaterial == null) {
            return null;
        }
        SM3Digest digest = new SM3Digest();
        digest.update(publicMaterial, 0, publicMaterial.length);
        byte[] out = new byte[digest.getDigestSize()];
        digest.doFinal(out, 0);
        return com.keyforge.audit.CanonicalJson.hex(out);
    }

    private static long value(Long value) {
        return value == null ? 0 : value;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
