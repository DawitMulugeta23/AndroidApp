package com.fileguard.app.domain.rules;

/**
 * Domain business validation rule for password strength and security policies.
 */
public class PasswordValidator {

    public enum Strength {
        WEAK,
        MEDIUM,
        STRONG,
        VERY_STRONG
    }

    public static boolean isValidLength(String password, int minLength) {
        return password != null && password.length() >= minLength;
    }

    public static Strength calculateStrength(String password) {
        if (password == null || password.length() < 6) {
            return Strength.WEAK;
        }

        boolean hasDigit = false;
        boolean hasUpper = false;
        boolean hasLower = false;
        boolean hasSpecial = false;

        for (char c : password.toCharArray()) {
            if (Character.isDigit(c)) hasDigit = true;
            else if (Character.isUpperCase(c)) hasUpper = true;
            else if (Character.isLowerCase(c)) hasLower = true;
            else hasSpecial = true;
        }

        int score = 0;
        if (password.length() >= 8) score++;
        if (password.length() >= 12) score++;
        if (hasDigit && hasLower) score++;
        if (hasUpper && hasSpecial) score++;

        if (score <= 1) return Strength.WEAK;
        if (score == 2) return Strength.MEDIUM;
        if (score == 3) return Strength.STRONG;
        return Strength.VERY_STRONG;
    }
}
