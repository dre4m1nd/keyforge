package com.keyforge.crypto;

import com.keyforge.audit.AuditService;
import com.keyforge.auth.ActorProvider;
import com.keyforge.common.Actor;
import com.keyforge.common.ApiException;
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
import com.keyforge.keymgmt.KeyMaterialMapper;
import com.keyforge.keymgmt.KeyMaterialRow;
import com.keyforge.keymgmt.KeyRow;
import java.util.Arrays;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class CryptoService {

    private final KeyMapper keyMapper;
    private final KeyMaterialMapper materialMapper;
    private final KeyHierarchyService hierarchy;
    private final CryptoEngine engine;
    private final EnvelopeCodec codec;
    private final AuditService auditService;
    private final ActorProvider actorProvider;
    private final RandomSource randomSource;
    private final int maxPayloadBytes;
    private final int maxAadBytes;

    public CryptoService(KeyMapper keyMapper, KeyMaterialMapper materialMapper,
                         KeyHierarchyService hierarchy, CryptoEngine engine, EnvelopeCodec codec,
                         AuditService auditService, ActorProvider actorProvider, RandomSource randomSource,
                         KeyForgeProperties properties) {
        this.keyMapper = keyMapper;
        this.materialMapper = materialMapper;
        this.hierarchy = hierarchy;
        this.engine = engine;
        this.codec = codec;
        this.auditService = auditService;
        this.actorProvider = actorProvider;
        this.randomSource = randomSource;
        this.maxPayloadBytes = properties.maxPayloadBytes();
        this.maxAadBytes = properties.maxAadBytes();
    }

    public EncryptResponse encrypt(EncryptRequest request) {
        Actor actor = actorProvider.current();
        UUID keyId = parseKeyId(request.keyId());
        KeyRow key = requireKey(keyId);
        requirePurpose(key, "ENCRYPT");
        KeyMaterialRow material = requireMaterial(keyId);
        byte[] plaintext = decode(request.plaintext(), maxPayloadBytes, "plaintext is invalid");
        byte[] aad = request.aad() == null ? new byte[0] : decode(request.aad(), maxAadBytes, "aad is invalid");
        byte[] dek = null;
        byte[] ciphertextAndTag = null;
        try {
            dek = hierarchy.unwrap(keyId, material.getVersion(), key.getType(),
                    KeyHierarchyService.ALG_SM4_GCM_128, material.getWrappedMaterial(), material.getWrapKekVersion());
            byte[] nonce = randomSource.nonce12();
            byte[] header = codec.buildHeader(keyId, material.getVersion(), nonce, plaintext.length);
            byte[] envelopeAad = concat(codec.aad(header), aad);
            ciphertextAndTag = engine.encrypt(dek, nonce, envelopeAad, plaintext);
            byte[] ciphertext = Arrays.copyOfRange(ciphertextAndTag, 0, ciphertextAndTag.length - 16);
            byte[] tag = Arrays.copyOfRange(ciphertextAndTag, ciphertextAndTag.length - 16,
                    ciphertextAndTag.length);
            byte[] envelope = codec.encode(header, ciphertext, tag);
            String encoded = Base64.getEncoder().encodeToString(envelope);
            auditService.record(actor, "CRYPTO_ENCRYPT", "KEY", keyId.toString(), "SUCCESS", null,
                    Map.of("keyVersion", material.getVersion(), "plaintextBytes", plaintext.length,
                            "envelopeBytes", envelope.length, "alg", "SM4-GCM-128"));
            return new EncryptResponse(encoded, new CryptoMeta(keyId, material.getVersion(), "SM4-GCM-128",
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
        KeyRow key = requireKey(keyId);
        requirePurpose(key, "DECRYPT");
        KeyMaterialRow material = requireMaterial(keyId);
        byte[] requestAad = request.aad() == null ? new byte[0]
                : decode(request.aad(), maxAadBytes, "aad is invalid");
        byte[] dek = null;
        byte[] plaintext = null;
        try {
            dek = hierarchy.unwrap(keyId, material.getVersion(), key.getType(),
                    KeyHierarchyService.ALG_SM4_GCM_128, material.getWrappedMaterial(), material.getWrapKekVersion());
            byte[] envelopeAad = concat(parsed.aad(), requestAad);
            plaintext = engine.decrypt(dek, parsed.header().nonce(), envelopeAad, parsed.ciphertext(),
                    parsed.tag());
            String encoded = Base64.getEncoder().encodeToString(plaintext);
            auditService.record(actor, "CRYPTO_DECRYPT", "KEY", keyId.toString(), "SUCCESS", null,
                    Map.of("keyVersion", material.getVersion(), "plaintextBytes", plaintext.length));
            return new DecryptResponse(encoded, new CryptoMeta(keyId, material.getVersion(), "SM4-GCM-128",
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
        KeyRow key = requireKey(keyId);
        requirePurpose(key, "SIGN");
        KeyMaterialRow material = requireMaterial(keyId);
        byte[] message = decode(request.message(), maxPayloadBytes, "message is invalid");
        byte[] scalar = null;
        try {
            scalar = hierarchy.unwrap(keyId, material.getVersion(), key.getType(),
                    KeyHierarchyService.ALG_SM2, material.getWrappedMaterial(), material.getWrapKekVersion());
            byte[] signature = engine.sign(scalar, message);
            SignMeta meta = signMeta(keyId, material.getVersion(), message);
            auditService.record(actor, "CRYPTO_SIGN", "KEY", keyId.toString(), "SUCCESS", null,
                    Map.of("keyVersion", material.getVersion(), "messageBytes", message.length));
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
        KeyRow key = requireKey(keyId);
        requirePurpose(key, "VERIFY");
        KeyMaterialRow material = requireMaterial(keyId);
        byte[] message = decode(request.message(), maxPayloadBytes, "message is invalid");
        byte[] signature = null;
        try {
            signature = Base64.getDecoder().decode(request.signature());
        } catch (IllegalArgumentException e) {
            signature = null;
        }
        boolean valid = signature != null && material.getPublicMaterial() != null
                && engine.verify(material.getPublicMaterial(), message, signature);
        SignMeta meta = signMeta(keyId, material.getVersion(), message);
        auditService.record(actor, "CRYPTO_VERIFY", "KEY", keyId.toString(), "SUCCESS", null,
                Map.of("keyVersion", material.getVersion(), "valid", valid, "messageBytes", message.length));
        Arrays.fill(message, (byte) 0);
        return new VerifyResponse(valid, meta);
    }

    public PublicKeyView publicKey(String keyIdValue) {
        UUID keyId = parseKeyId(keyIdValue);
        if (keyMapper.findById(keyId) == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        KeyMaterialRow material = materialMapper.find(keyId);
        if (material == null || material.getPublicMaterial() == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        return new PublicKeyView(keyId, material.getVersion(), "SM2", "sm2p256v1",
                Base64.getEncoder().encodeToString(material.getPublicMaterial()), CryptoEngine.SM2_USER_ID);
    }

    private KeyRow requireKey(UUID keyId) {
        KeyRow key = keyMapper.findById(keyId);
        if (key == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        if (!"ACTIVE".equals(key.getState())) {
            throw new ApiException(ErrorCode.INVALID_STATE);
        }
        return key;
    }

    private KeyMaterialRow requireMaterial(UUID keyId) {
        KeyMaterialRow material = materialMapper.find(keyId);
        if (material == null || material.getWrappedMaterial() == null) {
            throw new ApiException(ErrorCode.INVALID_STATE);
        }
        return material;
    }

    private static void requirePurpose(KeyRow key, String purpose) {
        boolean allowed = Arrays.stream(key.getPurposes().split(",")).map(String::trim)
                .anyMatch(purpose::equals);
        if (!allowed) {
            throw new ApiException(ErrorCode.UNSUPPORTED, "key purpose does not allow this operation");
        }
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
