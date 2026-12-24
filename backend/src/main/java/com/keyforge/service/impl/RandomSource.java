/**
 * 安全随机数与 nonce 生成组件。
 */
package com.keyforge.service.impl;

import java.security.SecureRandom;

import org.springframework.stereotype.Component;

@Component
public class RandomSource {

    private final SecureRandom random = new SecureRandom();

    public byte[] nextBytes(int length) {
        byte[] out = new byte[length];
        random.nextBytes(out);
        return out;
    }

    public byte[] nextNonce() {
        return nextBytes(12);
    }
}
