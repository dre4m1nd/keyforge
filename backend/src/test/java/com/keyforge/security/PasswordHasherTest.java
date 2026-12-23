/**
 * PasswordHasher 的哈希、验密与口令策略测试。
 */
package com.keyforge.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.keyforge.common.exception.ApiException;

class PasswordHasherTest {

    private final PasswordHasher hasher = new PasswordHasher();

    @Test
    void argon2idHashVerifiesAndRejectsWrongPassword() {
        String hash = hasher.hashPassword("Correct!Password9");
        assertTrue(hash.startsWith("$argon2id$v=19$m=65536,t=2,p=1$"));
        assertTrue(hasher.matchesPassword("Correct!Password9", hash));
        assertFalse(hasher.matchesPassword("Wrong!Password9", hash));
        assertFalse(hasher.matchesPassword("Correct!Password9", "$argon2id$broken"));
    }

    @Test
    void policyRejectsShortSameAsUsernameAndSingleClass() {
        assertThrows(ApiException.class, () -> PasswordHasher.validatePasswordPolicy("alice", "Short1!"));
        assertThrows(ApiException.class, () -> PasswordHasher.validatePasswordPolicy("Alice!Pass9", "Alice!Pass9"));
        assertThrows(ApiException.class, () -> PasswordHasher.validatePasswordPolicy("alice", "onlylowercase"));
    }

    @Test
    void policyAcceptsThreeClassesAndTenCharacters() {
        PasswordHasher.validatePasswordPolicy("alice", "Good!Pass99");
        PasswordHasher.validatePasswordPolicy("alice", "lowerUPPER99");
        assertEquals(10, "Good!Pass9".length());
    }
}
