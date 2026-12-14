package com.keyforge.keymgmt;

import com.keyforge.common.ApiException;
import com.keyforge.common.ErrorCode;
import com.keyforge.crypto.RandomSource;
import com.keyforge.security.MasterKeyProvider;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.Security;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.bouncycastle.asn1.gm.GMNamedCurves;
import org.bouncycastle.asn1.x9.X9ECParameters;
import org.bouncycastle.crypto.AsymmetricCipherKeyPair;
import org.bouncycastle.crypto.generators.ECKeyPairGenerator;
import org.bouncycastle.crypto.params.ECDomainParameters;
import org.bouncycastle.crypto.params.ECKeyGenerationParameters;
import org.bouncycastle.crypto.params.ECPrivateKeyParameters;
import org.bouncycastle.crypto.params.ECPublicKeyParameters;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.util.BigIntegers;
import org.springframework.stereotype.Service;

@Service
public class KeyHierarchyService {

    public record GeneratedMaterial(byte[] privateMaterial, byte[] publicMaterial) {
    }

    public record WrappedMaterial(byte[] blob, byte[] nonce, String algorithm, int kekVersion) {
    }

    public static final int ALG_SM4_GCM_128 = 1;
    public static final int ALG_SM2 = 2;

    private final KekMapper kekMapper;
    private final MasterKeyProvider masterKeyProvider;
    private final RandomSource randomSource;
    private final Clock clock;

    public KeyHierarchyService(KekMapper kekMapper, MasterKeyProvider masterKeyProvider,
                               RandomSource randomSource, Clock clock) {
        this.kekMapper = kekMapper;
        this.masterKeyProvider = masterKeyProvider;
        this.randomSource = randomSource;
        this.clock = clock;
        if (Security.getProvider("BC") == null) {
            Security.addProvider(new BouncyCastleProvider());
        }
    }

    public synchronized int ensureKek() {
        List<KekRow> active = kekMapper.active();
        if (active.size() > 1) {
            throw new IllegalStateException("multiple active KEKs detected; manual recovery required");
        }
        if (!active.isEmpty()) {
            return active.get(0).getVersion();
        }
        int version = 1;
        byte[] kek = randomSource.bytes(16);
        byte[] nonce = randomSource.nonce12();
        byte[] aad = ByteBuffer.allocate(9)
                .put("KFKEK".getBytes(StandardCharsets.US_ASCII))
                .putInt(version)
                .array();
        byte[] blob;
        try {
            blob = encrypt(masterKeyProvider.kekWrapKey(), nonce, aad, kek);
        } finally {
            Arrays.fill(kek, (byte) 0);
        }
        KekRow row = new KekRow();
        row.setVersion(version);
        row.setWrappedKey(blob);
        row.setWrapNonce(nonce);
        row.setState("ACTIVE");
        row.setCreatedAt(Instant.now(clock));
        kekMapper.insert(row);
        return version;
    }

    public GeneratedMaterial generate(String type) {
        if ("SYMMETRIC".equals(type)) {
            return new GeneratedMaterial(randomSource.bytes(16), null);
        }
        if (!"ASYMMETRIC".equals(type)) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "unsupported key type");
        }
        X9ECParameters curve = GMNamedCurves.getByName("sm2p256v1");
        ECDomainParameters domain = new ECDomainParameters(curve.getCurve(), curve.getG(), curve.getN(),
                curve.getH());
        ECKeyPairGenerator generator = new ECKeyPairGenerator();
        generator.init(new ECKeyGenerationParameters(domain, new java.security.SecureRandom()));
        AsymmetricCipherKeyPair pair = generator.generateKeyPair();
        BigInteger d = ((ECPrivateKeyParameters) pair.getPrivate()).getD();
        byte[] scalar = BigIntegers.asUnsignedByteArray(32, d);
        byte[] point = ((ECPublicKeyParameters) pair.getPublic()).getQ().getEncoded(false);
        return new GeneratedMaterial(scalar, point);
    }

    public WrappedMaterial wrap(UUID keyId, int version, String type, int algId, byte[] material, int kekVersion) {
        byte[] kek = unwrapKek(kekVersion);
        byte[] nonce = randomSource.nonce12();
        byte[] aad = targetAad(keyId, version, type, algId);
        byte[] blob;
        try {
            blob = encrypt(kek, nonce, aad, material);
        } finally {
            Arrays.fill(kek, (byte) 0);
        }
        return new WrappedMaterial(blob, nonce, algId == ALG_SM2 ? "SM4-GCM-128" : "SM4-GCM-128", kekVersion);
    }

    public byte[] unwrap(UUID keyId, int version, String type, int algId, byte[] blob, int kekVersion) {
        byte[] kek = unwrapKek(kekVersion);
        try {
            return decrypt(kek, targetAad(keyId, version, type, algId), blob);
        } finally {
            Arrays.fill(kek, (byte) 0);
        }
    }

    private byte[] unwrapKek(int kekVersion) {
        KekRow row = kekMapper.findByVersion(kekVersion);
        if (row == null || !"ACTIVE".equals(row.getState()) || row.getWrappedKey() == null) {
            throw new ApiException(ErrorCode.INTERNAL, "active KEK is unavailable");
        }
        byte[] aad = ByteBuffer.allocate(9)
                .put("KFKEK".getBytes(StandardCharsets.US_ASCII))
                .putInt(kekVersion)
                .array();
        try {
            return decrypt(masterKeyProvider.kekWrapKey(), aad, row.getWrappedKey());
        } catch (ApiException e) {
            throw new ApiException(ErrorCode.INTEGRITY_FAILED, "wrapped key integrity check failed");
        }
    }

    private static byte[] targetAad(UUID keyId, int version, String type, int algId) {
        byte typeByte = (byte) ("SYMMETRIC".equals(type) ? 1 : 2);
        ByteBuffer buffer = ByteBuffer.allocate(28);
        buffer.put("KFWRAP".getBytes(StandardCharsets.US_ASCII));
        buffer.putLong(keyId.getMostSignificantBits());
        buffer.putLong(keyId.getLeastSignificantBits());
        buffer.putInt(version);
        buffer.put(typeByte);
        buffer.put((byte) algId);
        return buffer.array();
    }

    private static byte[] encrypt(byte[] key, byte[] nonce, byte[] aad, byte[] plaintext) {
        try {
            Cipher cipher = Cipher.getInstance("SM4/GCM/NoPadding", "BC");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "SM4"), new GCMParameterSpec(128, nonce));
            cipher.updateAAD(aad);
            byte[] ciphertext = cipher.doFinal(plaintext);
            ByteBuffer out = ByteBuffer.allocate(nonce.length + ciphertext.length);
            out.put(nonce).put(ciphertext);
            return out.array();
        } catch (Exception e) {
            throw new ApiException(ErrorCode.INTERNAL, "key wrapping failed");
        }
    }

    private static byte[] decrypt(byte[] key, byte[] aad, byte[] blob) {
        if (blob == null || blob.length < 12 + 16) {
            throw new ApiException(ErrorCode.INTEGRITY_FAILED, "wrapped key integrity check failed");
        }
        byte[] nonce = Arrays.copyOfRange(blob, 0, 12);
        byte[] ciphertext = Arrays.copyOfRange(blob, 12, blob.length);
        try {
            Cipher cipher = Cipher.getInstance("SM4/GCM/NoPadding", "BC");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "SM4"), new GCMParameterSpec(128, nonce));
            cipher.updateAAD(aad);
            return cipher.doFinal(ciphertext);
        } catch (Exception e) {
            throw new ApiException(ErrorCode.INTEGRITY_FAILED, "wrapped key integrity check failed");
        }
    }
}
