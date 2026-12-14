package com.keyforge.crypto;

import com.keyforge.audit.AuditService;
import com.keyforge.auth.ActorProvider;
import com.keyforge.common.ApiException;
import com.keyforge.common.Actor;
import com.keyforge.common.ErrorCode;
import com.keyforge.common.RequestContext;
import com.keyforge.config.KeyForgeProperties;
import com.keyforge.crypto.dto.CryptoMeta;
import com.keyforge.crypto.dto.DecryptRequest;
import com.keyforge.crypto.dto.DecryptResponse;
import com.keyforge.crypto.dto.EncryptRequest;
import com.keyforge.crypto.dto.EncryptResponse;
import com.keyforge.keymgmt.KeyHierarchyService;
import com.keyforge.keymgmt.KeyMapper;
import com.keyforge.keymgmt.KeyMetaCache;
import com.keyforge.keymgmt.KeyRow;
import com.keyforge.keymgmt.KeyVersionMapper;
import com.keyforge.keymgmt.KeyVersionRow;
import com.keyforge.policy.AccessPolicyService;
import com.keyforge.usage.RedisRateLimiter;
import com.keyforge.usage.QuotaService;
import com.keyforge.crypto.dto.PublicKeyView;
import com.keyforge.crypto.dto.SignMeta;
import com.keyforge.crypto.dto.SignRequest;
import com.keyforge.crypto.dto.SignResponse;
import com.keyforge.crypto.dto.VerifyRequest;
import com.keyforge.crypto.dto.VerifyResponse;
import java.util.Arrays;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class CryptoService {

    private final KeyMapper keyMapper;
    private final KeyMetaCache keyCache;
    private final KeyVersionMapper versionMapper;
    private final KeyHierarchyService hierarchy;
    private final CryptoEngine engine;
    private final EnvelopeCodec codec;
    private final AccessPolicyService accessPolicy;
    private final QuotaService quotaService;
    private final RedisRateLimiter rateLimiter;
    private final AuditService auditService;
    private final ActorProvider actorProvider;
    private final RandomSource randomSource;
    private final int maxPayloadBytes;
    private final int maxAadBytes;

    public CryptoService(KeyMapper keyMapper, KeyMetaCache keyCache, KeyVersionMapper versionMapper,
                         KeyHierarchyService hierarchy,
                         CryptoEngine engine, EnvelopeCodec codec, AccessPolicyService accessPolicy,
                         QuotaService quotaService, RedisRateLimiter rateLimiter, AuditService auditService,
                         ActorProvider actorProvider, RandomSource randomSource, KeyForgeProperties properties) {
        this.keyMapper = keyMapper;
        this.keyCache = keyCache;
        this.versionMapper = versionMapper;
        this.hierarchy = hierarchy;
        this.engine = engine;
        this.codec = codec;
        this.accessPolicy = accessPolicy;
        this.quotaService = quotaService;
        this.rateLimiter = rateLimiter;
        this.auditService = auditService;
        this.actorProvider = actorProvider;
        this.randomSource = randomSource;
        this.maxPayloadBytes = properties.maxPayloadBytes();
        this.maxAadBytes = properties.maxAadBytes();
    }

    public EncryptResponse encrypt(EncryptRequest request) {
        Actor actor = actorProvider.current();
        UUID keyId = parseKeyId(request.keyId());
        KeyRow key = loadKey(keyId);
        if (key == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        accessPolicy.requirePermission(actor, key, "ENCRYPT");
        if (!"ACTIVE".equals(key.getState())) {
            throw new ApiException(ErrorCode.INVALID_STATE);
        }
        KeyVersionRow version = versionMapper.find(keyId, key.getActiveVersion());
        if (version == null || !"ACTIVE".equals(version.getState()) || version.getWrappedMaterial() == null) {
            throw new ApiException(ErrorCode.INVALID_STATE);
        }
        byte[] plaintext = decode(request.plaintext(), maxPayloadBytes, "plaintext is invalid");
        byte[] aad = request.aad() == null ? new byte[0] : decode(request.aad(), maxAadBytes, "aad is invalid");
        checkRateLimit(actor, keyId, "ENCRYPT");
        quotaService.consume(keyId);
        byte[] dek = null;
        byte[] ciphertextAndTag = null;
        try {
            dek = hierarchy.unwrap(keyId, version.getVersion(), key.getType(),
                    KeyHierarchyService.ALG_SM4_GCM_128, version.getWrappedMaterial(), version.getWrapKekVersion());
            byte[] nonce = randomSource.nonce12();
            byte[] header = codec.buildHeader(keyId, version.getVersion(), nonce, plaintext.length);
            byte[] envelopeAad = concat(codec.aad(header), aad);
            ciphertextAndTag = engine.encrypt(dek, nonce, envelopeAad, plaintext);
            byte[] ciphertext = Arrays.copyOfRange(ciphertextAndTag, 0, ciphertextAndTag.length - 16);
            byte[] tag = Arrays.copyOfRange(ciphertextAndTag, ciphertextAndTag.length - 16,
                    ciphertextAndTag.length);
            byte[] envelope = codec.encode(header, ciphertext, tag);
            String encoded = Base64.getEncoder().encodeToString(envelope);
            auditService.record(actor, "CRYPTO_ENCRYPT", "KEY", keyId.toString(), "SUCCESS", null,
                    Map.of("keyVersion", version.getVersion(), "plaintextBytes", plaintext.length,
                            "envelopeBytes", envelope.length, "alg", "SM4-GCM-128"));
            return new EncryptResponse(encoded, new CryptoMeta(keyId, version.getVersion(), "SM4-GCM-128",
                    plaintext.length, envelope.length, RequestContext.requestId()));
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

    public DecryptResponse decrypt(DecryptRequest request) {
        Actor actor = actorProvider.current();
        byte[] raw = decode(request.envelope(), maxPayloadBytes + EnvelopeCodec.TOTAL_OVERHEAD,
                "envelope is invalid");
        EnvelopeCodec.Parsed parsed = codec.decode(raw);
        UUID keyId = parsed.header().keyId();
        KeyRow key = loadKey(keyId);
        if (key == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        accessPolicy.requirePermission(actor, key, "DECRYPT");
        if (!"ACTIVE".equals(key.getState())) {
            throw new ApiException(ErrorCode.INVALID_STATE);
        }
        KeyVersionRow version = versionMapper.find(keyId, parsed.header().keyVersion());
        if (version == null) {
            throw new ApiException(ErrorCode.VERSION_NOT_FOUND);
        }
        if ("DESTROYED".equals(version.getState()) || "RETIRED".equals(version.getState())
                || version.getWrappedMaterial() == null) {
            throw new ApiException(ErrorCode.INVALID_STATE);
        }
        byte[] requestAad = request.aad() == null ? new byte[0]
                : decode(request.aad(), maxAadBytes, "aad is invalid");
        checkRateLimit(actor, keyId, "DECRYPT");
        quotaService.consume(keyId);
        byte[] dek = null;
        byte[] plaintext = null;
        try {
            dek = hierarchy.unwrap(keyId, version.getVersion(), key.getType(),
                    KeyHierarchyService.ALG_SM4_GCM_128, version.getWrappedMaterial(), version.getWrapKekVersion());
            byte[] envelopeAad = concat(parsed.aad(), requestAad);
            plaintext = engine.decrypt(dek, parsed.header().nonce(), envelopeAad, parsed.ciphertext(),
                    parsed.tag());
            String encoded = Base64.getEncoder().encodeToString(plaintext);
            auditService.record(actor, "CRYPTO_DECRYPT", "KEY", keyId.toString(), "SUCCESS", null,
                    Map.of("keyVersion", version.getVersion(), "plaintextBytes", plaintext.length,
                            "envelopeBytes", 0));
            return new DecryptResponse(encoded, new CryptoMeta(keyId, version.getVersion(), "SM4-GCM-128",
                    plaintext.length, raw.length, RequestContext.requestId()));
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

    public SignResponse sign(SignRequest request) {
        Actor actor = actorProvider.current();
        UUID keyId = parseKeyId(request.keyId());
        KeyRow key = loadKey(keyId);
        if (key == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        accessPolicy.requirePermission(actor, key, "SIGN");
        if (!"ACTIVE".equals(key.getState())) {
            throw new ApiException(ErrorCode.INVALID_STATE);
        }
        KeyVersionRow version = versionMapper.find(keyId, key.getActiveVersion());
        if (version == null || !"ACTIVE".equals(version.getState()) || version.getWrappedMaterial() == null) {
            throw new ApiException(ErrorCode.INVALID_STATE);
        }
        byte[] message = decode(request.message(), maxPayloadBytes, "message is invalid");
        checkRateLimit(actor, keyId, "SIGN");
        quotaService.consume(keyId);
        byte[] scalar = null;
        try {
            scalar = hierarchy.unwrap(keyId, version.getVersion(), key.getType(),
                    KeyHierarchyService.ALG_SM2, version.getWrappedMaterial(), version.getWrapKekVersion());
            byte[] signature = engine.sign(scalar, message);
            SignMeta meta = signMeta(keyId, version.getVersion(), message);
            auditService.record(actor, "CRYPTO_SIGN", "KEY", keyId.toString(), "SUCCESS", null,
                    Map.of("keyVersion", version.getVersion(), "messageBytes", message.length));
            return new SignResponse(Base64.getEncoder().encodeToString(signature), meta);
        } finally {
            if (scalar != null) {
                Arrays.fill(scalar, (byte) 0);
            }
            Arrays.fill(message, (byte) 0);
        }
    }

    public VerifyResponse verify(VerifyRequest request) {
        Actor actor = actorProvider.current();
        UUID keyId = parseKeyId(request.keyId());
        KeyRow key = loadKey(keyId);
        if (key == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        accessPolicy.requirePermission(actor, key, "VERIFY");
        if (!"ACTIVE".equals(key.getState())) {
            throw new ApiException(ErrorCode.INVALID_STATE);
        }
        KeyVersionRow version = versionMapper.find(keyId, key.getActiveVersion());
        if (version == null) {
            throw new ApiException(ErrorCode.VERSION_NOT_FOUND);
        }
        checkRateLimit(actor, keyId, "VERIFY");
        byte[] message = decode(request.message(), maxPayloadBytes, "message is invalid");
        byte[] signature = null;
        try {
            signature = Base64.getDecoder().decode(request.signature());
        } catch (IllegalArgumentException e) {
            signature = null;
        }
        boolean valid = signature != null && version.getPublicMaterial() != null
                && engine.verify(version.getPublicMaterial(), message, signature);
        SignMeta meta = signMeta(keyId, version.getVersion(), message);
        auditService.record(actor, "CRYPTO_VERIFY", "KEY", keyId.toString(), "SUCCESS", null,
                Map.of("keyVersion", version.getVersion(), "valid", valid, "messageBytes", message.length));
        Arrays.fill(message, (byte) 0);
        return new VerifyResponse(valid, meta);
    }

    public PublicKeyView publicKey(String keyIdValue) {
        Actor actor = actorProvider.current();
        UUID keyId = parseKeyId(keyIdValue);
        KeyRow key = loadKey(keyId);
        if (key == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        if ("USER".equals(actor.role())) {
            accessPolicy.requirePermission(actor, key, "VERIFY");
        } else if (!"ADMIN".equals(actor.role())) {
            throw new ApiException(ErrorCode.FORBIDDEN_ROLE);
        }
        KeyVersionRow version = versionMapper.find(keyId, key.getActiveVersion());
        if (version == null || version.getPublicMaterial() == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        return new PublicKeyView(keyId, version.getVersion(), "SM2", "sm2p256v1",
                Base64.getEncoder().encodeToString(version.getPublicMaterial()), CryptoEngine.SM2_USER_ID);
    }

    private SignMeta signMeta(UUID keyId, int keyVersion, byte[] message) {
        return new SignMeta("SM2-SM3", keyId, keyVersion,
                com.keyforge.audit.CanonicalJson.hex(engine.sm3(message)), CryptoEngine.SM2_USER_ID);
    }

    private void checkRateLimit(Actor actor, UUID keyId, String operation) {
        RedisRateLimiter.Decision decision = rateLimiter.acquire(actor.id().toString(), keyId.toString(),
                operation);
        if (!decision.allowed()) {
            throw new ApiException(ErrorCode.RATE_LIMITED);
        }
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
