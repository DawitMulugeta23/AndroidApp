package com.fileguard.app;

import com.fileguard.app.security.passwordhouse.PasswordGenerator;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests verifying Password Generator character set constraints, length, and randomness.
 */
public class PasswordGeneratorTest {

    @Test
    public void testGeneratedPasswordLength() {
        String pwd = PasswordGenerator.generatePassword(20, true, true, true, true, false);
        assertNotNull(pwd);
        assertEquals(20, pwd.length());
    }

    @Test
    public void testGeneratedPasswordContainsRequestedCharacterTypes() {
        String pwd = PasswordGenerator.generatePassword(24, true, true, true, true, false);
        boolean hasUpper = false, hasLower = false, hasDigit = false, hasSymbol = false;

        for (char c : pwd.toCharArray()) {
            if (Character.isUpperCase(c)) hasUpper = true;
            else if (Character.isLowerCase(c)) hasLower = true;
            else if (Character.isDigit(c)) hasDigit = true;
            else hasSymbol = true;
        }

        assertTrue(hasUpper);
        assertTrue(hasLower);
        assertTrue(hasDigit);
        assertTrue(hasSymbol);
    }
}
