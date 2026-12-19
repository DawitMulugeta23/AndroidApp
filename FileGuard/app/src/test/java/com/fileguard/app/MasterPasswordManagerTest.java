package com.fileguard.app;

import com.fileguard.app.security.passwordhouse.PasswordKeyDerivation;
import com.fileguard.app.security.passwordhouse.PasswordStrengthAnalyzer;

import org.junit.Test;

import javax.crypto.spec.SecretKeySpec;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests verifying Master Password key derivation, PBKDF2 iterations, and strength evaluation.
 */
public class MasterPasswordManagerTest {

    @Test
    public void testKeyDerivationDeterministic() throws Exception {
        char[] pwd = "MasterPassword2026!".toCharArray();
        byte[] salt = PasswordKeyDerivation.generateSalt();

        SecretKeySpec key1 = PasswordKeyDerivation.deriveKey(pwd, salt, 10000);
        SecretKeySpec key2 = PasswordKeyDerivation.deriveKey(pwd, salt, 10000);

        assertNotNull(key1);
        assertNotNull(key2);
        assertArrayEquals(key1.getEncoded(), key2.getEncoded());
    }

    @Test
    public void testPasswordStrengthEvaluation() {
        PasswordStrengthAnalyzer.AnalysisResult weak = PasswordStrengthAnalyzer.analyze("12345");
        assertEquals(PasswordStrengthAnalyzer.StrengthRating.VERY_WEAK, weak.getRating());

        PasswordStrengthAnalyzer.AnalysisResult strong = PasswordStrengthAnalyzer.analyze("SuperSecure!Pass2026#Key");
        assertTrue(strong.getRating() == PasswordStrengthAnalyzer.StrengthRating.STRONG || strong.getRating() == PasswordStrengthAnalyzer.StrengthRating.VERY_STRONG);
    }
}
