package com.keyforge.crypto;

import java.security.SecureRandom;
import org.springframework.stereotype.Component;

@Component
public class RandomSource {

    private final SecureRandom random = new SecureRandom();

    public byte[] bytes(int length) {
        byte[] out = new byte[length];
        random.nextBytes(out);
        return out;
    }

    public byte[] nonce12() {
        return bytes(12);
    }
}
