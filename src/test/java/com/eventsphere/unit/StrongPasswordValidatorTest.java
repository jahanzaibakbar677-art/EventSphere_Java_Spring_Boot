package com.eventsphere.unit;

import com.eventsphere.validation.StrongPasswordValidator;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StrongPasswordValidatorTest {

    private final StrongPasswordValidator validator = new StrongPasswordValidator();

    @Test
    void acceptsStrongPasswords() {
        assertTrue(validator.isValid("Password123", null));
        assertTrue(validator.isValid(null, null)); // presence is checked by @NotBlank
    }

    @Test
    void rejectsWeakPasswords() {
        assertFalse(validator.isValid("short1A", null));
        assertFalse(validator.isValid("alllowercase1", null));
        assertFalse(validator.isValid("ALLUPPERCASE1", null));
        assertFalse(validator.isValid("NoDigitsHere", null));
        assertFalse(validator.isValid("A1" + "a".repeat(71), null)); // > 72 bytes, BCrypt limit
    }
}
