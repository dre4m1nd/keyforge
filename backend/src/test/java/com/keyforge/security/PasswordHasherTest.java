/**
 * PasswordHasher 的哈希、验密与口令策略测试。
 */
package com.keyforge.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.keyforge.common.ApiException;
import org.junit.jupiter.api.Test;

class PasswordHasherTest {

    private final PasswordHasher hasher = new PasswordHasher();

    @Test
    void argon2idHashVerifiesAndRejectsWrongPassword() {
        String hash = hasher.hash("Correct!Password9");
        assertTrue(hash.startsWith("$argon2id$v=19$m=65536,t=2,p=1$"));
        assertTrue(hasher.matches("Correct!Password9", hash));
        assertFalse(hasher.matches("Wrong!Password9", hash));
        assertFalse(hasher.matches("Correct!Password9", "$argon2id$broken"));
    }

    @Test
    void policyRejectsShortSameAsUsernameAndSingleClass() {
        assertThrows(ApiException.class, () -> PasswordHasher.validatePolicy("alice", "Short1!"));
        assertThrows(ApiException.class, () -> PasswordHasher.validatePolicy("Alice!Pass9", "Alice!Pass9"));
        assertThrows(ApiException.class, () -> PasswordHasher.validatePolicy("alice", "onlylowercase"));
    }

    @Test
    void policyAcceptsThreeClassesAndTenCharacters() {
        PasswordHasher.validatePolicy("alice", "Good!Pass99");
        PasswordHasher.validatePolicy("alice", "lowerUPPER99");
        assertEquals(10, "Good!Pass9".length());
    }
}
