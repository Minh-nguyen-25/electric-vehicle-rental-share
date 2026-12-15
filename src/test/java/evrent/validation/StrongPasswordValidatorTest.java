package evrent.validation;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StrongPasswordValidatorTest {

    private final StrongPasswordValidator v = new StrongPasswordValidator();

    @Test
    void acceptsLongUncommonPasswordsWithoutCompositionRules() {
        assertTrue(v.isValid("correct horse battery", null));
        assertTrue(v.isValid("TestPass@123", null));
        assertTrue(v.isValid("xe dien thue 2026", null));
    }

    @Test
    void rejectsShortCommonRepeatedOrTooLong() {
        assertFalse(v.isValid("Ab1!", null));
        assertFalse(v.isValid("12345678", null));
        assertFalse(v.isValid("Password", null));
        assertFalse(v.isValid("aaaaaaaaaaaa", null));
        assertFalse(v.isValid("ă".repeat(40), null)); // 80 bytes > bcrypt's 72
    }
}
