/**
 * 主密钥（MK）读取与派生组件，用于 KEK 包裹与派生。
 */
package com.keyforge.security;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Base64;

import org.bouncycastle.crypto.digests.SM3Digest;
import org.bouncycastle.crypto.generators.HKDFBytesGenerator;
import org.bouncycastle.crypto.params.HKDFParameters;
import org.springframework.stereotype.Component;

import com.keyforge.config.properties.KeyForgeProperties;

/**
 * Loads the 32-byte master key and derives purpose-specific keys with HKDF-SM3.
 * The master key never leaves this component as a String.
 */
@Component
public class MasterKeyProvider {

    private final byte[] masterKey;
    private final byte[] kekWrapKey;
    private final byte[] auditMacKey;

    public MasterKeyProvider(KeyForgeProperties properties) {
        this.masterKey = readMasterKey(Path.of(properties.masterKeyFile()));
        this.kekWrapKey = deriveWithHkdf(masterKey, computeSm3Digest("keyforge/kek-wrap/salt"), "kek-wrap-v1", 16);
        this.auditMacKey = deriveWithHkdf(masterKey, computeSm3Digest("keyforge/audit/salt"), "audit-mac-v1", 32);
    }

    public byte[] getKekWrapKey() {
        return kekWrapKey.clone();
    }

    public byte[] getAuditMacKey() {
        return auditMacKey.clone();
    }

    private static byte[] readMasterKey(Path path) {
        try {
            byte[] encoded = Files.readAllBytes(path);
            byte[] key;
            try {
                key = Base64.getMimeDecoder().decode(encoded);
            } finally {
                Arrays.fill(encoded, (byte) 0);
            }
            if (key.length != 32) {
                Arrays.fill(key, (byte) 0);
                throw new IllegalStateException("master key must be 32 bytes");
            }
            return key;
        } catch (Exception e) {
            throw new IllegalStateException("cannot load master key from configured file", e);
        }
    }

    private static byte[] computeSm3Digest(String value) {
        SM3Digest digest = new SM3Digest();
        byte[] input = value.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        digest.update(input, 0, input.length);
        byte[] out = new byte[digest.getDigestSize()];
        digest.doFinal(out, 0);
        return out;
    }

    private static byte[] deriveWithHkdf(byte[] ikm, byte[] salt, String info, int length) {
        HKDFBytesGenerator generator = new HKDFBytesGenerator(new SM3Digest());
        generator.init(new HKDFParameters(ikm, salt, info.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        byte[] out = new byte[length];
        generator.generateBytes(out, 0, length);
        return out;
    }

    @jakarta.annotation.PreDestroy
    void wipeKeys() {
        Arrays.fill(masterKey, (byte) 0);
        Arrays.fill(kekWrapKey, (byte) 0);
        Arrays.fill(auditMacKey, (byte) 0);
    }
}
