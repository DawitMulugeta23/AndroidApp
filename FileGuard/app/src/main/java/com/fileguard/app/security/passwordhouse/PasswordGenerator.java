package com.fileguard.app.security.passwordhouse;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Secure password generator using Java SecureRandom.
 * Supports configurable length, character sets, and ambiguous character filtering.
 */
public class PasswordGenerator {

    private static final String LOWERCASE = "abcdefghijklmnopqrstuvwxyz";
    private static final String UPPERCASE = "ABCDEFGHIJKLMNOPQRSTUVWXYZ";
    private static final String DIGITS = "0123456789";
    private static final String SYMBOLS = "!@#$%^&*()_+-=[]{}|;:,.<>?";
    private static final String AMBIGUOUS = "1lI0Oo8B";

    public static String generatePassword(int length, boolean useUpper, boolean useLower,
                                         boolean useDigits, boolean useSymbols, boolean excludeAmbiguous) {
        int targetLength = Math.max(8, Math.min(64, length));
        if (!useUpper && !useLower && !useDigits && !useSymbols) {
            useLower = true;
            useDigits = true;
        }

        StringBuilder charPool = new StringBuilder();
        List<Character> mandatoryChars = new ArrayList<>();
        SecureRandom random = new SecureRandom();

        if (useLower) {
            String pool = filterAmbiguous(LOWERCASE, excludeAmbiguous);
            charPool.append(pool);
            mandatoryChars.add(pool.charAt(random.nextInt(pool.length())));
        }
        if (useUpper) {
            String pool = filterAmbiguous(UPPERCASE, excludeAmbiguous);
            charPool.append(pool);
            mandatoryChars.add(pool.charAt(random.nextInt(pool.length())));
        }
        if (useDigits) {
            String pool = filterAmbiguous(DIGITS, excludeAmbiguous);
            charPool.append(pool);
            mandatoryChars.add(pool.charAt(random.nextInt(pool.length())));
        }
        if (useSymbols) {
            String pool = filterAmbiguous(SYMBOLS, excludeAmbiguous);
            charPool.append(pool);
            mandatoryChars.add(pool.charAt(random.nextInt(pool.length())));
        }

        String fullPool = charPool.toString();
        List<Character> resultList = new ArrayList<>(mandatoryChars);

        while (resultList.size() < targetLength) {
            resultList.add(fullPool.charAt(random.nextInt(fullPool.length())));
        }

        Collections.shuffle(resultList, random);
        StringBuilder sb = new StringBuilder();
        for (char c : resultList) {
            sb.append(c);
        }
        return sb.toString();
    }

    private static String filterAmbiguous(String input, boolean exclude) {
        if (!exclude) return input;
        StringBuilder sb = new StringBuilder();
        for (char c : input.toCharArray()) {
            if (AMBIGUOUS.indexOf(c) == -1) {
                sb.append(c);
            }
        }
        return sb.length() > 0 ? sb.toString() : input;
    }
}
