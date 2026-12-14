package com.keyforge.keymgmt;

import com.keyforge.audit.AuditService;
import com.keyforge.auth.ActorProvider;
import com.keyforge.common.Actor;
import com.keyforge.common.ApiException;
import com.keyforge.common.ErrorCode;
import com.keyforge.common.PageResponse;
import com.keyforge.keymgmt.dto.CreateKeyRequest;
import com.keyforge.keymgmt.dto.KeyResponse;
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
    private final KeyMaterialMapper materialMapper;
    private final KeyHierarchyService hierarchy;
    private final ActorProvider actorProvider;
    private final AuditService auditService;
    private final Clock clock;

    public KeyLifecycleService(KeyMapper keyMapper, KeyMaterialMapper materialMapper,
                               KeyHierarchyService hierarchy, ActorProvider actorProvider,
                               AuditService auditService, Clock clock) {
        this.keyMapper = keyMapper;
        this.materialMapper = materialMapper;
        this.hierarchy = hierarchy;
        this.actorProvider = actorProvider;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Transactional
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
        key.setCreatedAt(now);
        key.setUpdatedAt(now);
        try {
            keyMapper.insert(key);
        } catch (DuplicateKeyException e) {
            throw new ApiException(ErrorCode.INVALID_STATE, "key name already exists");
        }

        KeyMaterialRow row = new KeyMaterialRow();
        row.setKeyId(keyId);
        row.setVersion(1);
        row.setWrappedMaterial(wrapped.blob());
        row.setWrapKekVersion(wrapped.kekVersion());
        row.setPublicMaterial(material.publicMaterial());
        row.setCreatedAt(now);
        materialMapper.insert(row);

        auditService.record(actor, "KEY_CREATE", "KEY", keyId.toString(), "SUCCESS", null,
                Map.of("name", key.getName(), "type", type, "algorithm", algorithm));
        return KeyResponse.of(key);
    }

    @Transactional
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
        Instant now = Instant.now(clock);
        keyMapper.updateState(keyId, "REVOKED", now);
        auditService.record(actor, "KEY_REVOKE", "KEY", keyId.toString(), "SUCCESS", null,
                Map.of("reason", reason));
        return KeyResponse.of(keyMapper.findById(keyId));
    }

    @Transactional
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
        materialMapper.delete(keyId);
        keyMapper.updateState(keyId, "DESTROYED", Instant.now(clock));
        auditService.record(actor, "KEY_DESTROY", "KEY", keyId.toString(), "SUCCESS", null,
                Map.of("reason", reason));
        return KeyResponse.of(keyMapper.findById(keyId));
    }

    public PageResponse<KeyView> list(String state, String type, int page, int size) {
        int safeSize = Math.max(1, Math.min(size, 200));
        int safePage = Math.max(0, page);
        List<KeyRow> rows = keyMapper.pageAll(blankToNull(state), blankToNull(type), safeSize,
                (long) safePage * safeSize);
        long total = keyMapper.countAll(blankToNull(state), blankToNull(type));
        return new PageResponse<>(rows.stream().map(KeyResponse::of).map(KeyResponse::key).toList(),
                safePage, safeSize, total);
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
