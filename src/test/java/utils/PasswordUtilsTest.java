package utils;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PasswordUtilsTest {
    @Test
    void shouldHashAndVerifyPassword() {
        String hash = PasswordUtils.hash("password");

        assertNotEquals("password", hash);
        assertTrue(PasswordUtils.verify("password", hash));
        assertFalse(PasswordUtils.verify("wrong", hash));
    }

    @Test
    void shouldCreateDifferentHashesForSamePassword() {
        String firstHash = PasswordUtils.hash("password");
        String secondHash = PasswordUtils.hash("password");

        assertNotEquals(firstHash, secondHash);
        assertTrue(PasswordUtils.verify("password", firstHash));
        assertTrue(PasswordUtils.verify("password", secondHash));
    }

    @Test
    void shouldRejectInvalidHash() {
        assertFalse(PasswordUtils.verify("password", "wrong-hash"));
        assertFalse(PasswordUtils.verify(null, "wrong-hash"));
        assertFalse(PasswordUtils.verify("password", null));
    }
}
