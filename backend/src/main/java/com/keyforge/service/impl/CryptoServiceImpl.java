/**
 * 密码运算服务实现。
 */
package com.keyforge.service.impl;

import com.keyforge.annotation.AuditLog;
import com.keyforge.service.AlgorithmPolicyService;
import com.keyforge.service.AppAccessService;
import com.keyforge.service.CryptoService;
import com.keyforge.service.KeyHierarchyService;
import com.keyforge.common.RateLimitException;
import com.keyforge.pojo.enums.AuditLevel;
import com.keyforge.security.ActorProvider;
import com.keyforge.mapper.UserMapper;
import com.keyforge.pojo.entity.UserRow;
import com.keyforge.common.Actor;
import com.keyforge.common.ApiException;
import com.keyforge.common.Denial;
import com.keyforge.common.DeniedException;
import com.keyforge.common.ErrorCode;
import com.keyforge.common.RequestContext;
import com.keyforge.config.KeyForgeProperties;
import com.keyforge.pojo.meta.CryptoMeta;
import com.keyforge.pojo.request.DecryptRequest;
import com.keyforge.pojo.response.DecryptResponse;
import com.keyforge.pojo.request.EncryptRequest;
import com.keyforge.pojo.response.EncryptResponse;
import com.keyforge.pojo.vo.PublicKeyVO;
import com.keyforge.pojo.meta.SignMeta;
import com.keyforge.pojo.request.SignRequest;
import com.keyforge.pojo.response.SignResponse;
import com.keyforge.pojo.request.VerifyRequest;
import com.keyforge.pojo.response.VerifyResponse;
import com.keyforge.mapper.KeyMapper;
import com.keyforge.pojo.entity.KeyRow;
import com.keyforge.mapper.KeyVersionMapper;
import com.keyforge.pojo.entity.KeyVersionRow;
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

    private record Access(KeyRow key, Actor actor, boolean override) {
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

    @AuditLog(action = "CRYPTO_ENCRYPT", level = AuditLevel.L1, resourceType = "KEY",
            resourceId = "#result.meta().keyId().toString()",
            ownerId = "#audit.keyOwner(#result.meta().keyId())",
            adminOverride = "#audit.override(#actor, #audit.keyOwner(#result.meta().keyId()))",
            detail = "{'keyVersion': #result.meta().keyVersion(), "
                    + "'plaintextBytes': #result.meta().plaintextBytes(), "
                    + "'envelopeBytes': #result.meta().envelopeBytes(), 'alg': #result.meta().alg()}")
    @Transactional
    public EncryptResponse encrypt(EncryptRequest request) {
        Access access = authorize(request.keyId(), "CRYPTO_ENCRYPT");
        KeyRow key = access.key();
        checkUsable(access, "CRYPTO_ENCRYPT", "ENCRYPT");
        applyRateLimit(access, "CRYPTO_ENCRYPT");
        consumeQuota(access, "CRYPTO_ENCRYPT");

        KeyVersionRow material = requireVersion(key.getId(), key.getActiveVersion(), access, "CRYPTO_ENCRYPT");
        byte[] plaintext = decode(request.plaintext(), maxPayloadBytes, "plaintext is invalid");
        byte[] aad = request.aad() == null ? new byte[0] : decode(request.aad(), maxAadBytes, "aad is invalid");
        byte[] dek = null;
        byte[] ciphertextAndTag = null;
        try {
            dek = hierarchy.unwrap(key.getId(), material.getVersion(), key.getType(),
                    KeyHierarchyService.ALG_SM4_GCM_128, material.getWrappedMaterial(),
                    material.getWrapKekVersion());
            byte[] nonce = randomSource.nonce12();
            byte[] header = codec.buildHeader(key.getId(), material.getVersion(), nonce, plaintext.length);
            byte[] envelopeAad = concat(codec.aad(header), aad);
            ciphertextAndTag = engine.encrypt(dek, nonce, envelopeAad, plaintext);
            byte[] ciphertext = Arrays.copyOfRange(ciphertextAndTag, 0, ciphertextAndTag.length - 16);
            byte[] tag = Arrays.copyOfRange(ciphertextAndTag, ciphertextAndTag.length - 16,
                    ciphertextAndTag.length);
            byte[] envelope = codec.encode(header, ciphertext, tag);
            String encoded = Base64.getEncoder().encodeToString(envelope);
            return new EncryptResponse(encoded, new CryptoMeta(key.getId(), material.getVersion(),
                    "SM4-GCM-128", plaintext.length, envelope.length, RequestContext.requestId()));
        } catch (DeniedException e) {
            throw e;
        } catch (ApiException e) {
            throw denied(access, "CRYPTO_ENCRYPT", e.errorCode(), AuditLevel.L3, Map.of());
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

    @AuditLog(action = "CRYPTO_DECRYPT", level = AuditLevel.L1, resourceType = "KEY",
            resourceId = "#result.meta().keyId().toString()",
            ownerId = "#audit.keyOwner(#result.meta().keyId())",
            adminOverride = "#audit.override(#actor, #audit.keyOwner(#result.meta().keyId()))",
            detail = "{'keyVersion': #result.meta().keyVersion(), "
                    + "'plaintextBytes': #result.meta().plaintextBytes()}")
    @Transactional
    public DecryptResponse decrypt(DecryptRequest request) {
        byte[] raw = decode(request.envelope(), maxPayloadBytes + EnvelopeCodec.TOTAL_OVERHEAD,
                "envelope is invalid");
        EnvelopeCodec.Parsed parsed = codec.decode(raw);
        Access access = authorize(parsed.header().keyId().toString(), "CRYPTO_DECRYPT");
        KeyRow key = access.key();
        checkUsable(access, "CRYPTO_DECRYPT", "DECRYPT");
        applyRateLimit(access, "CRYPTO_DECRYPT");
        consumeQuota(access, "CRYPTO_DECRYPT");

        KeyVersionRow material = requireVersion(key.getId(), parsed.header().keyVersion(), access,
                "CRYPTO_DECRYPT");
        byte[] requestAad = request.aad() == null ? new byte[0]
                : decode(request.aad(), maxAadBytes, "aad is invalid");
        byte[] dek = null;
        byte[] plaintext = null;
        try {
            dek = hierarchy.unwrap(key.getId(), material.getVersion(), key.getType(),
                    KeyHierarchyService.ALG_SM4_GCM_128, material.getWrappedMaterial(),
                    material.getWrapKekVersion());
            byte[] envelopeAad = concat(parsed.aad(), requestAad);
            plaintext = engine.decrypt(dek, parsed.header().nonce(), envelopeAad, parsed.ciphertext(),
                    parsed.tag());
            String encoded = Base64.getEncoder().encodeToString(plaintext);
            return new DecryptResponse(encoded, new CryptoMeta(key.getId(), material.getVersion(),
                    "SM4-GCM-128", plaintext.length, raw.length, RequestContext.requestId()));
        } catch (DeniedException e) {
            throw e;
        } catch (ApiException e) {
            throw denied(access, "CRYPTO_DECRYPT", e.errorCode(), AuditLevel.L3, Map.of());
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

    @AuditLog(action = "CRYPTO_SIGN", level = AuditLevel.L1, resourceType = "KEY",
            resourceId = "#result.meta().keyId().toString()",
            ownerId = "#audit.keyOwner(#result.meta().keyId())",
            adminOverride = "#audit.override(#actor, #audit.keyOwner(#result.meta().keyId()))",
            detail = "{'keyVersion': #result.meta().keyVersion(), "
                    + "'messageBytes': #audit.base64Bytes(#p0.message())}")
    @Transactional
    public SignResponse sign(SignRequest request) {
        Access access = authorize(request.keyId(), "CRYPTO_SIGN");
        KeyRow key = access.key();
        checkUsable(access, "CRYPTO_SIGN", "SIGN");
        applyRateLimit(access, "CRYPTO_SIGN");
        consumeQuota(access, "CRYPTO_SIGN");

        KeyVersionRow material = requireVersion(key.getId(), key.getActiveVersion(), access, "CRYPTO_SIGN");
        byte[] message = decode(request.message(), maxPayloadBytes, "message is invalid");
        byte[] scalar = null;
        try {
            scalar = hierarchy.unwrap(key.getId(), material.getVersion(), key.getType(),
                    KeyHierarchyService.ALG_SM2, material.getWrappedMaterial(), material.getWrapKekVersion());
            byte[] signature = engine.sign(scalar, message);
            SignMeta meta = signMeta(key.getId(), material.getVersion(), message);
            return new SignResponse(Base64.getEncoder().encodeToString(signature), meta);
        } catch (DeniedException e) {
            throw e;
        } catch (ApiException e) {
            throw denied(access, "CRYPTO_SIGN", e.errorCode(), AuditLevel.L3, Map.of());
        } finally {
            if (scalar != null) {
                Arrays.fill(scalar, (byte) 0);
            }
            Arrays.fill(message, (byte) 0);
        }
    }

    @AuditLog(action = "CRYPTO_VERIFY", level = AuditLevel.L1, resourceType = "KEY",
            resourceId = "#result.meta().keyId().toString()",
            ownerId = "#audit.keyOwner(#result.meta().keyId())",
            adminOverride = "#audit.override(#actor, #audit.keyOwner(#result.meta().keyId()))",
            detail = "{'keyVersion': #result.meta().keyVersion(), 'valid': #result.valid(), "
                    + "'messageBytes': #audit.base64Bytes(#p0.message())}")
    @Transactional
    public VerifyResponse verify(VerifyRequest request) {
        Access access = authorize(request.keyId(), "CRYPTO_VERIFY");
        KeyRow key = access.key();
        checkUsable(access, "CRYPTO_VERIFY", "VERIFY");
        applyRateLimit(access, "CRYPTO_VERIFY");
        consumeQuota(access, "CRYPTO_VERIFY");

        KeyVersionRow material = requireVersion(key.getId(), key.getActiveVersion(), access, "CRYPTO_VERIFY");
        byte[] message = decode(request.message(), maxPayloadBytes, "message is invalid");
        byte[] signature;
        try {
            signature = Base64.getDecoder().decode(request.signature());
        } catch (IllegalArgumentException e) {
            signature = null;
        }
        boolean valid = signature != null && material.getPublicMaterial() != null
                && engine.verify(material.getPublicMaterial(), message, signature);
        SignMeta meta = signMeta(key.getId(), material.getVersion(), message);
        Arrays.fill(message, (byte) 0);
        return new VerifyResponse(valid, meta);
    }

    public PublicKeyVO publicKey(String keyIdValue) {
        UUID keyId = parseKeyId(keyIdValue);
        Actor actor = actorProvider.current();
        KeyRow key = keyMapper.findById(keyId);
        if (key == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        if (actor.isApp()) {
            Access access = new Access(key, actor, false);
            if (!key.getOwnerId().equals(actor.ownerId())) {
                throw denied(access, "CRYPTO_VERIFY", ErrorCode.NOT_FOUND, AuditLevel.L4,
                        Map.of("reason", "not the key owner"));
            }
            Set<String> permissions = appAccessService.grantPermissions(actor.appId(), keyId);
            if (permissions.isEmpty()) {
                throw denied(access, "CRYPTO_VERIFY", ErrorCode.NOT_FOUND, AuditLevel.L4,
                        Map.of("reason", "key is not granted to app"));
            }
            if (!permissions.contains("VERIFY")) {
                throw denied(access, "CRYPTO_VERIFY", ErrorCode.FORBIDDEN_ROLE, AuditLevel.L4,
                        Map.of("requiredPermission", "VERIFY"));
            }
            checkUsable(access, "CRYPTO_VERIFY", "VERIFY");
        } else {
            if ("USER".equals(actor.role()) && !key.getOwnerId().equals(actor.id())) {
                throw new ApiException(ErrorCode.NOT_FOUND);
            }
            if ("AUDITOR".equals(actor.role())) {
                // auditors may inspect public material but cannot use the key
            }
        }
        KeyVersionRow material = versionMapper.find(keyId, key.getActiveVersion());
        if (material == null || material.getPublicMaterial() == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        return new PublicKeyVO(keyId, material.getVersion(), "SM2", "sm2p256v1",
                Base64.getEncoder().encodeToString(material.getPublicMaterial()), CryptoEngine.SM2_USER_ID);
    }

    private Access authorize(String keyIdValue, String action) {
        Actor actor = actorProvider.current();
        KeyRow key = keyMapper.findById(parseKeyId(keyIdValue));
        if (key == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        if (actor.isApp()) {
            Access probe = new Access(key, actor, false);
            if (!key.getOwnerId().equals(actor.ownerId())) {
                throw denied(probe, action, ErrorCode.NOT_FOUND, AuditLevel.L4,
                        Map.of("reason", "not the key owner"));
            }
            Set<String> permissions = appAccessService.grantPermissions(actor.appId(), key.getId());
            if (permissions.isEmpty()) {
                throw denied(probe, action, ErrorCode.NOT_FOUND, AuditLevel.L4,
                        Map.of("reason", "key is not granted to app"));
            }
            String required = purposeForAction(action);
            if (!permissions.contains(required)) {
                throw denied(probe, action, ErrorCode.FORBIDDEN_ROLE, AuditLevel.L4,
                        Map.of("requiredPermission", required));
            }
            return probe;
        }
        if (!"USER".equals(actor.role()) && !"ADMIN".equals(actor.role())) {
            Access probe = new Access(key, actor, false);
            throw denied(probe, action, ErrorCode.FORBIDDEN_ROLE, AuditLevel.L4, Map.of());
        }
        if ("USER".equals(actor.role()) && !key.getOwnerId().equals(actor.id())) {
            Access probe = new Access(key, actor, false);
            throw denied(probe, action, ErrorCode.NOT_FOUND, AuditLevel.L4,
                    Map.of("reason", "not the key owner"));
        }
        boolean override = "ADMIN".equals(actor.role()) && !key.getOwnerId().equals(actor.id());
        return new Access(key, actor, override);
    }

    private void checkUsable(Access access, String action, String purpose) {
        KeyRow key = access.key();
        if (!algorithmPolicy.isEnabled(key.getAlgorithm())) {
            throw denied(access, action, ErrorCode.ALGORITHM_DISABLED, AuditLevel.L3, Map.of());
        }
        UserRow owner = userMapper.findById(key.getOwnerId());
        if (owner == null || !"ACTIVE".equals(owner.getState())) {
            throw denied(access, action, ErrorCode.KEY_FROZEN, AuditLevel.L3,
                    Map.of("ownerState", owner == null ? "MISSING" : owner.getState()));
        }
        if (!"ACTIVE".equals(key.getState())) {
            throw denied(access, action, ErrorCode.INVALID_STATE, AuditLevel.L2,
                    Map.of("state", key.getState()));
        }
        boolean allowed = Arrays.stream(key.getPurposes().split(",")).map(String::trim)
                .anyMatch(purpose::equals);
        if (!allowed) {
            throw denied(access, action, ErrorCode.UNSUPPORTED, AuditLevel.L3, Map.of("purpose", purpose));
        }
    }

    private void applyRateLimit(Access access, String action) {
        long retryAfter = rateLimiter.acquire(access.actor().id() + ":" + access.key().getId());
        if (retryAfter > 0) {
            throw new RateLimitException(retryAfter, denial(access, action, ErrorCode.RATE_LIMITED,
                    AuditLevel.L3, Map.of("retryAfterSeconds", retryAfter)));
        }
    }

    private void consumeQuota(Access access, String action) {
        if (keyMapper.consumeQuota(access.key().getId()) == 0) {
            throw denied(access, action, ErrorCode.QUOTA_EXCEEDED, AuditLevel.L3,
                    Map.of("scope", "KEY"));
        }
        boolean consumesUserQuota = access.actor().isApp() || "USER".equals(access.actor().role());
        UUID quotaOwner = access.actor().isApp() ? access.key().getOwnerId() : access.actor().id();
        if (consumesUserQuota && userMapper.consumeQuota(quotaOwner) == 0) {
            throw denied(access, action, ErrorCode.QUOTA_EXCEEDED, AuditLevel.L3,
                    Map.of("scope", "USER"));
        }
    }

    private KeyVersionRow requireVersion(UUID keyId, int version, Access access, String action) {
        KeyVersionRow material = versionMapper.find(keyId, version);
        if (material == null || material.getWrappedMaterial() == null) {
            throw denied(access, action, ErrorCode.INVALID_STATE, AuditLevel.L3,
                    Map.of("version", version));
        }
        return material;
    }

    private Denial denial(Access access, String action, ErrorCode code, AuditLevel level,
                          Map<String, Object> detail) {
        return new Denial(access.actor(), level, action, "KEY", access.key().getId().toString(),
                access.key().getOwnerId(), access.override(), code.code(),
                withAppContext(access.actor(), detail));
    }

    private static Map<String, Object> withAppContext(Actor actor, Map<String, Object> detail) {
        if (!actor.isApp()) {
            return detail;
        }
        Map<String, Object> enriched = new LinkedHashMap<>(detail);
        enriched.put("appId", actor.appId().toString());
        enriched.put("appName", actor.username());
        enriched.put("credentialId", actor.credentialId().toString());
        return enriched;
    }

    private static String purposeForAction(String action) {
        return switch (action) {
            case "CRYPTO_ENCRYPT" -> "ENCRYPT";
            case "CRYPTO_DECRYPT" -> "DECRYPT";
            case "CRYPTO_SIGN" -> "SIGN";
            case "CRYPTO_VERIFY" -> "VERIFY";
            default -> throw new IllegalArgumentException("unsupported crypto action: " + action);
        };
    }

    private DeniedException denied(Access access, String action, ErrorCode code, AuditLevel level,
                                   Map<String, Object> detail) {
        return new DeniedException(code, code.defaultDetail(), denial(access, action, code, level, detail));
    }

    private SignMeta signMeta(UUID keyId, int keyVersion, byte[] message) {
        return new SignMeta("SM2-SM3", keyId, keyVersion, hex(engine.sm3(message)), CryptoEngine.SM2_USER_ID);
    }

    private static String hex(byte[] bytes) {
        StringBuilder out = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) {
            out.append(Character.forDigit((value >> 4) & 0xF, 16));
            out.append(Character.forDigit(value & 0xF, 16));
        }
        return out.toString();
    }

    private static byte[] concat(byte[] left, byte[] right) {
        byte[] out = new byte[left.length + right.length];
        System.arraycopy(left, 0, out, 0, left.length);
        System.arraycopy(right, 0, out, left.length, right.length);
        return out;
    }

    private static UUID parseKeyId(String value) {
        try {
            return UUID.fromString(value);
        } catch (RuntimeException e) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
    }

    private static byte[] decode(String value, int maxBytes, String detail) {
        try {
            byte[] decoded = Base64.getDecoder().decode(value);
            if (decoded.length > maxBytes) {
                throw new ApiException(ErrorCode.PAYLOAD_TOO_LARGE);
            }
            return decoded;
        } catch (IllegalArgumentException e) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, detail);
        }
    }
}
