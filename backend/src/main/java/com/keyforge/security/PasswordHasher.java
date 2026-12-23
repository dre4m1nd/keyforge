/**
 * 口令哈希与口令复杂度校验组件（Argon2id）。
 */
package com.keyforge.security;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Locale;
import org.bouncycastle.crypto.generators.Argon2BytesGenerator;
import org.bouncycastle.crypto.params.Argon2Parameters;
import org.springframework.stereotype.Component;

@Component
public class PasswordHasher {

    private static final int SALT_LENGTH = 16;
    private static final int HASH_LENGTH = 32;
    private static final int ITERATIONS = 2;
    private static final int MEMORY_KIB = 65536;
    private static final int PARALLELISM = 1;

    private final SecureRandom random = new SecureRandom();
    private final String dummyHash;

    public PasswordHasher() {
        this.dummyHash = hashPassword("dummy-password-for-timing");
    }

    public String hashPassword(String password) {
        byte[] salt = new byte[SALT_LENGTH];
        random.nextBytes(salt);
        byte[] hash = deriveHash(password, salt);
        return "$argon2id$v=19$m=" + MEMORY_KIB + ",t=" + ITERATIONS + ",p=" + PARALLELISM + "$"
                + Base64.getEncoder().withoutPadding().encodeToString(salt) + "$"
                + Base64.getEncoder().withoutPadding().encodeToString(hash);
    }

    public boolean matchesPassword(String password, String encoded) {
        if (encoded == null || !encoded.startsWith("$argon2id$")) {
            return false;
        }
        try {
            String[] parts = encoded.split("\\$");
            if (parts.length != 6) {
                return false;
            }
            String[] params = parts[3].split(",");
            int memory = Integer.parseInt(params[0].substring(2));
            int iterations = Integer.parseInt(params[1].substring(2));
            int parallelism = Integer.parseInt(params[2].substring(2));
            byte[] salt = Base64.getDecoder().decode(parts[4]);
            byte[] expected = Base64.getDecoder().decode(parts[5]);
            byte[] actual = deriveHash(password, salt, memory, iterations, parallelism, expected.length);
            boolean equal = MessageDigest.isEqual(expected, actual);
            java.util.Arrays.fill(actual, (byte) 0);
            return equal;
        } catch (RuntimeException e) {
            return false;
        }
    }

    public void verifyDummyPassword(String password) {
        matchesPassword(password, dummyHash);
    }

    private static byte[] deriveHash(String password, byte[] salt) {
        return deriveHash(password, salt, MEMORY_KIB, ITERATIONS, PARALLELISM, HASH_LENGTH);
    }

    private static byte[] deriveHash(String password, byte[] salt, int memory, int iterations,
                                   int parallelism, int length) {
        Argon2Parameters params = new Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
                .withVersion(Argon2Parameters.ARGON2_VERSION_13)
                .withIterations(iterations)
                .withMemoryAsKB(memory)
                .withParallelism(parallelism)
                .withSalt(salt)
                .build();
        Argon2BytesGenerator generator = new Argon2BytesGenerator();
        generator.init(params);
        byte[] out = new byte[length];
        generator.generateBytes(password.getBytes(java.nio.charset.StandardCharsets.UTF_8), out);
        return out;
    }

    public static void validatePasswordPolicy(String username, String password) {
        if (password == null || password.length() < 10) {
            throw new com.keyforge.common.exception.ApiException(com.keyforge.pojo.enums.ErrorCodeEnum.INVALID_REQUEST,
                    "password must be at least 10 characters");
        }
        if (password.equals(username)) {
            throw new com.keyforge.common.exception.ApiException(com.keyforge.pojo.enums.ErrorCodeEnum.INVALID_REQUEST,
                    "password must differ from username");
        }
        int classes = 0;
        if (password.chars().anyMatch(Character::isUpperCase)) {
            classes++;
        }
        if (password.chars().anyMatch(Character::isLowerCase)) {
            classes++;
        }
        if (password.chars().anyMatch(Character::isDigit)) {
            classes++;
        }
        if (password.chars().anyMatch(ch -> !Character.isLetterOrDigit(ch))) {
            classes++;
        }
        if (classes < 3) {
            throw new com.keyforge.common.exception.ApiException(com.keyforge.pojo.enums.ErrorCodeEnum.INVALID_REQUEST,
                    "password must contain at least three character classes");
        }
        if (password.toLowerCase(Locale.ROOT).contains(" ")) {
            throw new com.keyforge.common.exception.ApiException(com.keyforge.pojo.enums.ErrorCodeEnum.INVALID_REQUEST,
                    "password must not contain spaces");
        }
    }
}
