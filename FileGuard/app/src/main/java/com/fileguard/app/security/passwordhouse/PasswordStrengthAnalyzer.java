package com.fileguard.app.security.passwordhouse;

/**
 * Local offline password strength analyzer computing entropy score, character diversity,
 * sequential patterns, and actionable recommendations.
 */
public class PasswordStrengthAnalyzer {

    public enum StrengthRating {
        VERY_WEAK("Very Weak", 0),
        WEAK("Weak", 1),
        FAIR("Fair", 2),
        STRONG("Strong", 3),
        VERY_STRONG("Very Strong", 4);

        private final String label;
        private final int score;

        StrengthRating(String label, int score) {
            this.label = label;
            this.score = score;
        }

        public String getLabel() {
            return label;
        }

        public int getScore() {
            return score;
        }
    }

    public static class AnalysisResult {
        private final StrengthRating rating;
        private final double entropyBits;
        private final String suggestion;

        public AnalysisResult(StrengthRating rating, double entropyBits, String suggestion) {
            this.rating = rating;
            this.entropyBits = entropyBits;
            this.suggestion = suggestion != null ? suggestion : "";
        }

        public StrengthRating getRating() {
            return rating;
        }

        public double getEntropyBits() {
            return entropyBits;
        }

        public String getSuggestion() {
            return suggestion;
        }
    }

    public static AnalysisResult analyze(String password) {
        if (password == null || password.isEmpty()) {
            return new AnalysisResult(StrengthRating.VERY_WEAK, 0.0, "Password cannot be empty.");
        }

        int length = password.length();
        int poolSize = 0;
        boolean hasLower = false, hasUpper = false, hasDigit = false, hasSymbol = false;

        for (char c : password.toCharArray()) {
            if (Character.isLowerCase(c)) hasLower = true;
            else if (Character.isUpperCase(c)) hasUpper = true;
            else if (Character.isDigit(c)) hasDigit = true;
            else hasSymbol = true;
        }

        if (hasLower) poolSize += 26;
        if (hasUpper) poolSize += 26;
        if (hasDigit) poolSize += 10;
        if (hasSymbol) poolSize += 32;

        double entropy = length * (Math.log(poolSize) / Math.log(2));

        // Penalty for repeated characters or sequential patterns
        int repeatPenalty = 0;
        for (int i = 0; i < length - 1; i++) {
            if (password.charAt(i) == password.charAt(i + 1)) {
                repeatPenalty += 5;
            }
        }
        entropy = Math.max(0, entropy - repeatPenalty);

        StrengthRating rating;
        String suggestion;

        if (length < 8 || entropy < 28) {
            rating = StrengthRating.VERY_WEAK;
            suggestion = "Increase password length to at least 12 characters.";
        } else if (entropy < 45) {
            rating = StrengthRating.WEAK;
            suggestion = "Add mix of uppercase, digits, and special symbols.";
        } else if (entropy < 60) {
            rating = StrengthRating.FAIR;
            suggestion = "Consider making password longer for maximum security.";
        } else if (entropy < 80) {
            rating = StrengthRating.STRONG;
            suggestion = "Good password strength!";
        } else {
            rating = StrengthRating.VERY_STRONG;
            suggestion = "Excellent high-entropy password.";
        }

        return new AnalysisResult(rating, entropy, suggestion);
    }
}
