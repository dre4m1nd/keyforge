/**
 * 密码运算服务实现。
 */
package com.keyforge.service.impl;

import com.keyforge.annotation.AuditLog;
import com.keyforge.common.*;
import com.keyforge.common.exception.ApiException;
import com.keyforge.common.exception.DeniedException;
import com.keyforge.common.exception.RateLimitException;
import com.keyforge.config.properties.KeyForgeProperties;
import com.keyforge.service.AlgorithmPolicyService;
import com.keyforge.service.AppAccessService;
import com.keyforge.service.CryptoService;
import com.keyforge.service.KeyHierarchyService;
import com.keyforge.pojo.enums.AuditLevelEnum;
import com.keyforge.pojo.enums.ErrorCodeEnum;
import com.keyforge.security.ActorProvider;
import com.keyforge.mapper.UserMapper;
import com.keyforge.pojo.entity.UserDO;
import com.keyforge.pojo.meta.CryptoMetadata;
import com.keyforge.pojo.request.DecryptRequest;
import com.keyforge.pojo.response.DecryptResponse;
import com.keyforge.pojo.request.EncryptRequest;
import com.keyforge.pojo.response.EncryptResponse;
import com.keyforge.pojo.vo.PublicKeyVO;
import com.keyforge.pojo.meta.SignMetadata;
import com.keyforge.pojo.request.SignRequest;
import com.keyforge.pojo.response.SignResponse;
import com.keyforge.pojo.request.VerifyRequest;
import com.keyforge.pojo.response.VerifyResponse;
import com.keyforge.mapper.KeyMapper;
import com.keyforge.pojo.entity.KeyDO;
import com.keyforge.mapper.KeyVersionMapper;
import com.keyforge.pojo.entity.KeyVersionDO;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CryptoServiceImpl implements CryptoService {

    private record CryptoAccess(KeyDO key, Actor actor, boolean adminOverride) {
    }

    private final KeyMapper keyMapper;
    private final KeyVersionMapper versionMapper;
    private final KeyHierarchyService hierarchy;
    private final CryptoEngine engine;
    private final EnvelopeCodec codec;
    private final AlgorithmPolicyService algorithmPolicy;
    private final UserMapper userMapper;
    private final ActorProvider actorProvider;
    private final AppAccessService appAccessService;
    private final RandomSource randomSource;
    private final RateLimiter rateLimiter;
    private final int maxPayloadBytes;
    private final int maxAadBytes;

    public CryptoServiceImpl(KeyMapper keyMapper, KeyVersionMapper versionMapper, KeyHierarchyService hierarchy,
                         CryptoEngine engine, EnvelopeCodec codec, AlgorithmPolicyService algorithmPolicy,
                         UserMapper userMapper, ActorProvider actorProvider,
                         AppAccessService appAccessService, RandomSource randomSource, RateLimiter rateLimiter,
                         KeyForgeProperties properties) {
        this.keyMapper = keyMapper;
        this.versionMapper = versionMapper;
        this.hierarchy = hierarchy;
        this.engine = engine;
        this.codec = codec;
        this.algorithmPolicy = algorithmPolicy;
        this.userMapper = userMapper;
        this.actorProvider = actorProvider;
        this.appAccessService = appAccessService;
        this.randomSource = randomSource;
        this.rateLimiter = rateLimiter;
        this.maxPayloadBytes = properties.maxPayloadBytes();
        this.maxAadBytes = properties.maxAadBytes();
    }

    @AuditLog(action = "CRYPTO_ENCRYPT", level = AuditLevelEnum.L1, resourceType = "KEY",
            resourceId = "#result.meta().keyId().toString()",
            ownerId = "#audit.findKeyOwnerId(#result.meta().keyId())",
            adminOverride = "#audit.isAdminOverride(#actor, #audit.findKeyOwnerId(#result.meta().keyId()))",
            detail = "{'keyVersion': #result.meta().keyVersion(), "
                    + "'plaintextBytes': #result.meta().plaintextBytes(), "
                    + "'envelopeBytes': #result.meta().envelopeBytes(), 'alg': #result.meta().alg()}")
    @Transactional
    public EncryptResponse encrypt(EncryptRequest request) {
        CryptoAccess access = authorizeAccess(request.keyId(), "CRYPTO_ENCRYPT");
        KeyDO key = access.key();
        validateKeyUsable(access, "CRYPTO_ENCRYPT", "ENCRYPT");
        applyRateLimit(access, "CRYPTO_ENCRYPT");
        consumeQuota(access, "CRYPTO_ENCRYPT");

        KeyVersionDO material = requireKeyVersion(key.getId(), key.getActiveVersion(), access, "CRYPTO_ENCRYPT");
        byte[] plaintext = decodeBase64(request.plaintext(), maxPayloadBytes, "plaintext is invalid");
        byte[] aad = request.aad() == null ? new byte[0] : decodeBase64(request.aad(), maxAadBytes, "aad is invalid");
        byte[] dek = null;
        byte[] ciphertextAndTag = null;
        try {
            dek = hierarchy.unwrapKeyMaterial(key.getId(), material.getVersion(), key.getType(),
                    KeyHierarchyService.ALG_SM4_GCM_128, material.getWrappedMaterial(),
                    material.getWrapKekVersion());
            byte[] nonce = randomSource.nextNonce();
            byte[] header = codec.buildHeaderBytes(key.getId(), material.getVersion(), nonce, plaintext.length);
            byte[] envelopeAad = concatBytes(codec.buildAssociatedData(header), aad);
            ciphertextAndTag = engine.encrypt(dek, nonce, envelopeAad, plaintext);
            byte[] ciphertext = Arrays.copyOfRange(ciphertextAndTag, 0, ciphertextAndTag.length - 16);
            byte[] tag = Arrays.copyOfRange(ciphertextAndTag, ciphertextAndTag.length - 16,
                    ciphertextAndTag.length);
            byte[] envelope = codec.encodeEnvelope(header, ciphertext, tag);
            String encoded = Base64.getEncoder().encodeToString(envelope);
            return new EncryptResponse(encoded, new CryptoMetadata(key.getId(), material.getVersion(),
                    "SM4-GCM-128", plaintext.length, envelope.length, RequestContext.getRequestId()));
        } catch (DeniedException e) {
            throw e;
        } catch (ApiException e) {
            throw createDeniedException(access, "CRYPTO_ENCRYPT", e.errorCode(), AuditLevelEnum.L3, Map.of());
        } finally {
            if (dek != null) {
                Arrays.fill(dek, (byte) 0);
            }
            if (ciphertextAndTag != null) {
                Arrays.fill(ciphertextAndTag, (byte) 0);
            }
            Arrays.fill(plaintext, (byte) 0);
            Arrays.fill(aad, (byte) 0);
        }
    }

    @AuditLog(action = "CRYPTO_DECRYPT", level = AuditLevelEnum.L1, resourceType = "KEY",
            resourceId = "#result.meta().keyId().toString()",
            ownerId = "#audit.findKeyOwnerId(#result.meta().keyId())",
            adminOverride = "#audit.isAdminOverride(#actor, #audit.findKeyOwnerId(#result.meta().keyId()))",
            detail = "{'keyVersion': #result.meta().keyVersion(), "
                    + "'plaintextBytes': #result.meta().plaintextBytes()}")
    @Transactional
    public DecryptResponse decrypt(DecryptRequest request) {
        byte[] raw = decodeBase64(request.envelope(), maxPayloadBytes + EnvelopeCodec.TOTAL_OVERHEAD,
                "envelope is invalid");
        EnvelopeCodec.ParsedEnvelope parsed = codec.decodeEnvelope(raw);
        CryptoAccess access = authorizeAccess(parsed.header().keyId().toString(), "CRYPTO_DECRYPT");
        KeyDO key = access.key();
        validateKeyUsable(access, "CRYPTO_DECRYPT", "DECRYPT");
        applyRateLimit(access, "CRYPTO_DECRYPT");
        consumeQuota(access, "CRYPTO_DECRYPT");

        KeyVersionDO material = requireKeyVersion(key.getId(), parsed.header().keyVersion(), access,
                "CRYPTO_DECRYPT");
        byte[] requestAad = request.aad() == null ? new byte[0]
                : decodeBase64(request.aad(), maxAadBytes, "aad is invalid");
        byte[] dek = null;
        byte[] plaintext = null;
        try {
            dek = hierarchy.unwrapKeyMaterial(key.getId(), material.getVersion(), key.getType(),
                    KeyHierarchyService.ALG_SM4_GCM_128, material.getWrappedMaterial(),
                    material.getWrapKekVersion());
            byte[] envelopeAad = concatBytes(parsed.associatedData(), requestAad);
            plaintext = engine.decrypt(dek, parsed.header().nonce(), envelopeAad, parsed.ciphertext(),
                    parsed.tag());
            String encoded = Base64.getEncoder().encodeToString(plaintext);
            return new DecryptResponse(encoded, new CryptoMetadata(key.getId(), material.getVersion(),
                    "SM4-GCM-128", plaintext.length, raw.length, RequestContext.getRequestId()));
        } catch (DeniedException e) {
            throw e;
        } catch (ApiException e) {
            throw createDeniedException(access, "CRYPTO_DECRYPT", e.errorCode(), AuditLevelEnum.L3, Map.of());
        } finally {
            if (dek != null) {
                Arrays.fill(dek, (byte) 0);
            }
            if (plaintext != null) {
                Arrays.fill(plaintext, (byte) 0);
            }
            Arrays.fill(raw, (byte) 0);
            Arrays.fill(requestAad, (byte) 0);
        }
    }

    @AuditLog(action = "CRYPTO_SIGN", level = AuditLevelEnum.L1, resourceType = "KEY",
            resourceId = "#result.meta().keyId().toString()",
            ownerId = "#audit.findKeyOwnerId(#result.meta().keyId())",
            adminOverride = "#audit.isAdminOverride(#actor, #audit.findKeyOwnerId(#result.meta().keyId()))",
            detail = "{'keyVersion': #result.meta().keyVersion(), "
                    + "'messageBytes': #audit.getBase64DecodedLength(#p0.message())}")
    @Transactional
    public SignResponse sign(SignRequest request) {
        CryptoAccess access = authorizeAccess(request.keyId(), "CRYPTO_SIGN");
        KeyDO key = access.key();
        validateKeyUsable(access, "CRYPTO_SIGN", "SIGN");
        applyRateLimit(access, "CRYPTO_SIGN");
        consumeQuota(access, "CRYPTO_SIGN");

        KeyVersionDO material = requireKeyVersion(key.getId(), key.getActiveVersion(), access, "CRYPTO_SIGN");
        byte[] message = decodeBase64(request.message(), maxPayloadBytes, "message is invalid");
        byte[] scalar = null;
        try {
            scalar = hierarchy.unwrapKeyMaterial(key.getId(), material.getVersion(), key.getType(),
                    KeyHierarchyService.ALG_SM2, material.getWrappedMaterial(), material.getWrapKekVersion());
            byte[] signature = engine.sign(scalar, message);
            SignMetadata meta = createSignMetadata(key.getId(), material.getVersion(), message);
            return new SignResponse(Base64.getEncoder().encodeToString(signature), meta);
        } catch (DeniedException e) {
            throw e;
        } catch (ApiException e) {
            throw createDeniedException(access, "CRYPTO_SIGN", e.errorCode(), AuditLevelEnum.L3, Map.of());
        } finally {
            if (scalar != null) {
                Arrays.fill(scalar, (byte) 0);
            }
            Arrays.fill(message, (byte) 0);
        }
    }

    @AuditLog(action = "CRYPTO_VERIFY", level = AuditLevelEnum.L1, resourceType = "KEY",
            resourceId = "#result.meta().keyId().toString()",
            ownerId = "#audit.findKeyOwnerId(#result.meta().keyId())",
            adminOverride = "#audit.isAdminOverride(#actor, #audit.findKeyOwnerId(#result.meta().keyId()))",
            detail = "{'keyVersion': #result.meta().keyVersion(), 'valid': #result.valid(), "
                    + "'messageBytes': #audit.getBase64DecodedLength(#p0.message())}")
    @Transactional
    public VerifyResponse verify(VerifyRequest request) {
        CryptoAccess access = authorizeAccess(request.keyId(), "CRYPTO_VERIFY");
        KeyDO key = access.key();
        validateKeyUsable(access, "CRYPTO_VERIFY", "VERIFY");
        applyRateLimit(access, "CRYPTO_VERIFY");
        consumeQuota(access, "CRYPTO_VERIFY");

        KeyVersionDO material = requireKeyVersion(key.getId(), key.getActiveVersion(), access, "CRYPTO_VERIFY");
        byte[] message = decodeBase64(request.message(), maxPayloadBytes, "message is invalid");
        byte[] signature;
        try {
            signature = Base64.getDecoder().decode(request.signature());
        } catch (IllegalArgumentException e) {
            signature = null;
        }
        boolean valid = signature != null && material.getPublicMaterial() != null
                && engine.verify(material.getPublicMaterial(), message, signature);
        SignMetadata meta = createSignMetadata(key.getId(), material.getVersion(), message);
        Arrays.fill(message, (byte) 0);
        return new VerifyResponse(valid, meta);
    }

    public PublicKeyVO getPublicKey(String keyIdValue) {
        UUID keyId = parseKeyId(keyIdValue);
        Actor actor = actorProvider.getCurrentActor();
        KeyDO key = keyMapper.getById(keyId);
        if (key == null) {
            throw new ApiException(ErrorCodeEnum.NOT_FOUND);
        }
        if (actor.isApp()) {
            CryptoAccess access = new CryptoAccess(key, actor, false);
            if (!key.getOwnerId().equals(actor.ownerId())) {
                throw createDeniedException(access, "CRYPTO_VERIFY", ErrorCodeEnum.NOT_FOUND, AuditLevelEnum.L4,
                        Map.of("reason", "not the key owner"));
            }
            Set<String> permissions = appAccessService.getGrantPermissions(actor.appId(), keyId);
            if (permissions.isEmpty()) {
                throw createDeniedException(access, "CRYPTO_VERIFY", ErrorCodeEnum.NOT_FOUND, AuditLevelEnum.L4,
                        Map.of("reason", "key is not granted to app"));
            }
            if (!permissions.contains("VERIFY")) {
                throw createDeniedException(access, "CRYPTO_VERIFY", ErrorCodeEnum.FORBIDDEN_ROLE, AuditLevelEnum.L4,
                        Map.of("requiredPermission", "VERIFY"));
            }
            validateKeyUsable(access, "CRYPTO_VERIFY", "VERIFY");
        } else {
            if ("USER".equals(actor.role()) && !key.getOwnerId().equals(actor.id())) {
                throw new ApiException(ErrorCodeEnum.NOT_FOUND);
            }
            if ("AUDITOR".equals(actor.role())) {
                // auditors may inspect public material but cannot use the key
            }
        }
        KeyVersionDO material = versionMapper.getByKeyIdAndVersion(keyId, key.getActiveVersion());
        if (material == null || material.getPublicMaterial() == null) {
            throw new ApiException(ErrorCodeEnum.NOT_FOUND);
        }
        return new PublicKeyVO(keyId, material.getVersion(), "SM2", "sm2p256v1",
                Base64.getEncoder().encodeToString(material.getPublicMaterial()), CryptoEngine.SM2_USER_ID);
    }

    private CryptoAccess authorizeAccess(String keyIdValue, String action) {
        Actor actor = actorProvider.getCurrentActor();
        KeyDO key = keyMapper.getById(parseKeyId(keyIdValue));
        if (key == null) {
            throw new ApiException(ErrorCodeEnum.NOT_FOUND);
        }
        if (actor.isApp()) {
            CryptoAccess probe = new CryptoAccess(key, actor, false);
            if (!key.getOwnerId().equals(actor.ownerId())) {
                throw createDeniedException(probe, action, ErrorCodeEnum.NOT_FOUND, AuditLevelEnum.L4,
                        Map.of("reason", "not the key owner"));
            }
            Set<String> permissions = appAccessService.getGrantPermissions(actor.appId(), key.getId());
            if (permissions.isEmpty()) {
                throw createDeniedException(probe, action, ErrorCodeEnum.NOT_FOUND, AuditLevelEnum.L4,
                        Map.of("reason", "key is not granted to app"));
            }
            String required = getPurposeForAction(action);
            if (!permissions.contains(required)) {
                throw createDeniedException(probe, action, ErrorCodeEnum.FORBIDDEN_ROLE, AuditLevelEnum.L4,
                        Map.of("requiredPermission", required));
            }
            return probe;
        }
        if (!"USER".equals(actor.role()) && !"ADMIN".equals(actor.role())) {
            CryptoAccess probe = new CryptoAccess(key, actor, false);
            throw createDeniedException(probe, action, ErrorCodeEnum.FORBIDDEN_ROLE, AuditLevelEnum.L4, Map.of());
        }
        if ("USER".equals(actor.role()) && !key.getOwnerId().equals(actor.id())) {
            CryptoAccess probe = new CryptoAccess(key, actor, false);
            throw createDeniedException(probe, action, ErrorCodeEnum.NOT_FOUND, AuditLevelEnum.L4,
                    Map.of("reason", "not the key owner"));
        }
        boolean adminOverride = "ADMIN".equals(actor.role()) && !key.getOwnerId().equals(actor.id());
        return new CryptoAccess(key, actor, adminOverride);
    }

    private void validateKeyUsable(CryptoAccess access, String action, String purpose) {
        KeyDO key = access.key();
        if (!algorithmPolicy.isEnabled(key.getAlgorithm())) {
            throw createDeniedException(access, action, ErrorCodeEnum.ALGORITHM_DISABLED, AuditLevelEnum.L3, Map.of());
        }
        UserDO owner = userMapper.getById(key.getOwnerId());
        if (owner == null || !"ACTIVE".equals(owner.getState())) {
            throw createDeniedException(access, action, ErrorCodeEnum.KEY_FROZEN, AuditLevelEnum.L3,
                    Map.of("ownerState", owner == null ? "MISSING" : owner.getState()));
        }
        if (!"ACTIVE".equals(key.getState())) {
            throw createDeniedException(access, action, ErrorCodeEnum.INVALID_STATE, AuditLevelEnum.L2,
                    Map.of("state", key.getState()));
        }
        boolean allowed = Arrays.stream(key.getPurposes().split(",")).map(String::trim)
                .anyMatch(purpose::equals);
        if (!allowed) {
            throw createDeniedException(access, action, ErrorCodeEnum.UNSUPPORTED, AuditLevelEnum.L3, Map.of("purpose", purpose));
        }
    }

    private void applyRateLimit(CryptoAccess access, String action) {
        long retryAfter = rateLimiter.acquireToken(access.actor().id() + ":" + access.key().getId());
        if (retryAfter > 0) {
            throw new RateLimitException(retryAfter, createDenial(access, action, ErrorCodeEnum.RATE_LIMITED,
                    AuditLevelEnum.L3, Map.of("retryAfterSeconds", retryAfter)));
        }
    }

    private void consumeQuota(CryptoAccess access, String action) {
        if (keyMapper.consumeQuota(access.key().getId()) == 0) {
            throw createDeniedException(access, action, ErrorCodeEnum.QUOTA_EXCEEDED, AuditLevelEnum.L3,
                    Map.of("scope", "KEY"));
        }
        boolean consumesUserQuota = access.actor().isApp() || "USER".equals(access.actor().role());
        UUID quotaOwner = access.actor().isApp() ? access.key().getOwnerId() : access.actor().id();
        if (consumesUserQuota && userMapper.consumeQuota(quotaOwner) == 0) {
            throw createDeniedException(access, action, ErrorCodeEnum.QUOTA_EXCEEDED, AuditLevelEnum.L3,
                    Map.of("scope", "USER"));
        }
    }

    private KeyVersionDO requireKeyVersion(UUID keyId, int version, CryptoAccess access, String action) {
        KeyVersionDO material = versionMapper.getByKeyIdAndVersion(keyId, version);
        if (material == null || material.getWrappedMaterial() == null) {
            throw createDeniedException(access, action, ErrorCodeEnum.INVALID_STATE, AuditLevelEnum.L3,
                    Map.of("version", version));
        }
        return material;
    }

    private Denial createDenial(CryptoAccess access, String action, ErrorCodeEnum code, AuditLevelEnum level,
                          Map<String, Object> detail) {
        return new Denial(access.actor(), level, action, "KEY", access.key().getId().toString(),
                access.key().getOwnerId(), access.adminOverride(), code.code(),
                enrichAuditDetail(access.actor(), detail));
    }

    private static Map<String, Object> enrichAuditDetail(Actor actor, Map<String, Object> detail) {
        if (!actor.isApp()) {
            return detail;
        }
        Map<String, Object> enriched = new LinkedHashMap<>(detail);
        enriched.put("appId", actor.appId().toString());
        enriched.put("appName", actor.username());
        enriched.put("credentialId", actor.credentialId().toString());
        return enriched;
    }

    private static String getPurposeForAction(String action) {
        return switch (action) {
            case "CRYPTO_ENCRYPT" -> "ENCRYPT";
            case "CRYPTO_DECRYPT" -> "DECRYPT";
            case "CRYPTO_SIGN" -> "SIGN";
            case "CRYPTO_VERIFY" -> "VERIFY";
            default -> throw new IllegalArgumentException("unsupported crypto action: " + action);
        };
    }

    private DeniedException createDeniedException(CryptoAccess access, String action, ErrorCodeEnum code, AuditLevelEnum level,
                                   Map<String, Object> detail) {
        return new DeniedException(code, code.defaultDetail(), createDenial(access, action, code, level, detail));
    }

    private SignMetadata createSignMetadata(UUID keyId, int keyVersion, byte[] message) {
        return new SignMetadata("SM2-SM3", keyId, keyVersion, toHex(engine.computeSm3Digest(message)), CryptoEngine.SM2_USER_ID);
    }

    private static String toHex(byte[] bytes) {
        StringBuilder out = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) {
            out.append(Character.forDigit((value >> 4) & 0xF, 16));
            out.append(Character.forDigit(value & 0xF, 16));
        }
        return out.toString();
    }

    private static byte[] concatBytes(byte[] left, byte[] right) {
        byte[] out = new byte[left.length + right.length];
        System.arraycopy(left, 0, out, 0, left.length);
        System.arraycopy(right, 0, out, left.length, right.length);
        return out;
    }

    private static UUID parseKeyId(String value) {
        try {
            return UUID.fromString(value);
        } catch (RuntimeException e) {
            throw new ApiException(ErrorCodeEnum.NOT_FOUND);
        }
    }

    private static byte[] decodeBase64(String value, int maxBytes, String detail) {
        try {
            byte[] decoded = Base64.getDecoder().decode(value);
            if (decoded.length > maxBytes) {
                throw new ApiException(ErrorCodeEnum.PAYLOAD_TOO_LARGE);
            }
            return decoded;
        } catch (IllegalArgumentException e) {
            throw new ApiException(ErrorCodeEnum.INVALID_REQUEST, detail);
        }
    }
}
