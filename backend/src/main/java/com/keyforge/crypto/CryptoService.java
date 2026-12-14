package com.keyforge.crypto;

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
import com.keyforge.common.RequestContext;
import com.keyforge.config.KeyForgeProperties;
import com.keyforge.crypto.dto.CryptoMeta;
import com.keyforge.crypto.dto.DecryptRequest;
import com.keyforge.crypto.dto.DecryptResponse;
import com.keyforge.crypto.dto.EncryptRequest;
import com.keyforge.crypto.dto.EncryptResponse;
import com.keyforge.crypto.dto.PublicKeyView;
import com.keyforge.crypto.dto.SignMeta;
import com.keyforge.crypto.dto.SignRequest;
import com.keyforge.crypto.dto.SignResponse;
import com.keyforge.crypto.dto.VerifyRequest;
import com.keyforge.crypto.dto.VerifyResponse;
import com.keyforge.keymgmt.KeyHierarchyService;
import com.keyforge.keymgmt.KeyMapper;
import com.keyforge.keymgmt.KeyRow;
import com.keyforge.keymgmt.KeyVersionMapper;
import com.keyforge.keymgmt.KeyVersionRow;
import java.util.Arrays;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CryptoService {

    private record Access(KeyRow key, Actor actor, boolean override) {
    }

    private final KeyMapper keyMapper;
    private final KeyVersionMapper versionMapper;
    private final KeyHierarchyService hierarchy;
    private final CryptoEngine engine;
    private final EnvelopeCodec codec;
    private final AlgorithmPolicyService algorithmPolicy;
    private final UserMapper userMapper;
    private final AuditService auditService;
    private final ActorProvider actorProvider;
    private final RandomSource randomSource;
    private final RateLimiter rateLimiter;
    private final int maxPayloadBytes;
    private final int maxAadBytes;

    public CryptoService(KeyMapper keyMapper, KeyVersionMapper versionMapper, KeyHierarchyService hierarchy,
                         CryptoEngine engine, EnvelopeCodec codec, AlgorithmPolicyService algorithmPolicy,
                         UserMapper userMapper, AuditService auditService, ActorProvider actorProvider,
                         RandomSource randomSource, RateLimiter rateLimiter, KeyForgeProperties properties) {
        this.keyMapper = keyMapper;
        this.versionMapper = versionMapper;
        this.hierarchy = hierarchy;
        this.engine = engine;
        this.codec = codec;
        this.algorithmPolicy = algorithmPolicy;
        this.userMapper = userMapper;
        this.auditService = auditService;
        this.actorProvider = actorProvider;
        this.randomSource = randomSource;
        this.rateLimiter = rateLimiter;
        this.maxPayloadBytes = properties.maxPayloadBytes();
        this.maxAadBytes = properties.maxAadBytes();
    }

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
            auditSuccess(access, "CRYPTO_ENCRYPT", Map.of("keyVersion", material.getVersion(),
                    "plaintextBytes", plaintext.length, "envelopeBytes", envelope.length, "alg", "SM4-GCM-128"));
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
            auditSuccess(access, "CRYPTO_DECRYPT", Map.of("keyVersion", material.getVersion(),
                    "plaintextBytes", plaintext.length));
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
            auditSuccess(access, "CRYPTO_SIGN", Map.of("keyVersion", material.getVersion(),
                    "messageBytes", message.length));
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
        auditSuccess(access, "CRYPTO_VERIFY", Map.of("keyVersion", material.getVersion(), "valid", valid,
                "messageBytes", message.length));
        Arrays.fill(message, (byte) 0);
        return new VerifyResponse(valid, meta);
    }

    public PublicKeyView publicKey(String keyIdValue) {
        UUID keyId = parseKeyId(keyIdValue);
        Actor actor = actorProvider.current();
        KeyRow key = keyMapper.findById(keyId);
        if (key == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        if ("USER".equals(actor.role()) && !key.getOwnerId().equals(actor.id())) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        if ("AUDITOR".equals(actor.role())) {
            // auditors may inspect public material but cannot use the key
        }
        KeyVersionRow material = versionMapper.find(keyId, key.getActiveVersion());
        if (material == null || material.getPublicMaterial() == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        return new PublicKeyView(keyId, material.getVersion(), "SM2", "sm2p256v1",
                Base64.getEncoder().encodeToString(material.getPublicMaterial()), CryptoEngine.SM2_USER_ID);
    }

    private Access authorize(String keyIdValue, String action) {
        Actor actor = actorProvider.current();
        KeyRow key = keyMapper.findById(parseKeyId(keyIdValue));
        if (key == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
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
        if ("USER".equals(access.actor().role()) && userMapper.consumeQuota(access.actor().id()) == 0) {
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

    private void auditSuccess(Access access, String action, Map<String, Object> detail) {
        AuditLevel level = access.override() ? AuditLevel.L3 : AuditLevel.L1;
        auditService.record(access.actor(), level, action, "KEY", access.key().getId().toString(),
                access.key().getOwnerId(), access.override(), "SUCCESS", null, detail);
    }

    private Denial denial(Access access, String action, ErrorCode code, AuditLevel level,
                          Map<String, Object> detail) {
        return new Denial(access.actor(), level, action, "KEY", access.key().getId().toString(),
                access.key().getOwnerId(), access.override(), code.code(), detail);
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
