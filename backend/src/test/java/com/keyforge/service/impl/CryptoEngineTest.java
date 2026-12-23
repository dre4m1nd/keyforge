/**
 * CryptoEngine 的 SM4-GCM、SM3 与 SM2 运算测试。
 */
package com.keyforge.service.impl;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.keyforge.common.exception.ApiException;
import com.keyforge.pojo.enums.ErrorCodeEnum;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

class CryptoEngineTest {

    private final CryptoEngine engine = new CryptoEngine();

    @Test
    void sm4GcmRoundTripsTextAndEmptyPlaintext() {
        byte[] dek = new byte[16];
        Arrays.fill(dek, (byte) 0x24);
        byte[] nonce = new byte[12];
        Arrays.fill(nonce, (byte) 0x42);
        byte[] aad = "archive-1".getBytes(StandardCharsets.UTF_8);

        for (byte[] plaintext : new byte[][]{new byte[0], "hello keyforge".getBytes(StandardCharsets.UTF_8)}) {
            byte[] ciphertextAndTag = engine.encrypt(dek, nonce, aad, plaintext);
            assertEquals(plaintext.length + 16, ciphertextAndTag.length);
            byte[] ciphertext = Arrays.copyOfRange(ciphertextAndTag, 0, plaintext.length);
            byte[] tag = Arrays.copyOfRange(ciphertextAndTag, plaintext.length, ciphertextAndTag.length);
            assertArrayEquals(plaintext, engine.decrypt(dek, nonce, aad, ciphertext, tag));
        }
    }

    @Test
    void wrongAadAndTamperedTagFailIntegrity() {
        byte[] dek = new byte[16];
        byte[] nonce = new byte[12];
        byte[] plaintext = "bound".getBytes(StandardCharsets.UTF_8);
        byte[] aad = "archive-1".getBytes(StandardCharsets.UTF_8);
        byte[] ciphertextAndTag = engine.encrypt(dek, nonce, aad, plaintext);
        byte[] ciphertext = Arrays.copyOfRange(ciphertextAndTag, 0, plaintext.length);
        byte[] tag = Arrays.copyOfRange(ciphertextAndTag, plaintext.length, ciphertextAndTag.length);

        ApiException wrongAad = assertThrows(ApiException.class, () -> engine.decrypt(dek, nonce,
                "archive-2".getBytes(StandardCharsets.UTF_8), ciphertext, tag));
        assertEquals(ErrorCodeEnum.INTEGRITY_FAILED, wrongAad.errorCode());

        byte[] tampered = tag.clone();
        tampered[0] ^= 0x01;
        ApiException badTag = assertThrows(ApiException.class, () -> engine.decrypt(dek, nonce, aad,
                ciphertext, tampered));
        assertEquals(ErrorCodeEnum.INTEGRITY_FAILED, badTag.errorCode());
    }
}
