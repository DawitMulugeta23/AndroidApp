package com.fileguard.app.utils;

import android.util.Log;

/**
 * Thread-safe logging utility for FileGuard application.
 */
public final class AppLogger {

    private static final String DEFAULT_TAG = "FileGuard";

    private AppLogger() {
        // Private constructor
    }

    public static void d(String tag, String message) {
        try {
            Log.d(formatTag(tag), message);
        } catch (Throwable t) {
            System.out.println("D/" + formatTag(tag) + ": " + message);
        }
    }

    public static void i(String tag, String message) {
        try {
            Log.i(formatTag(tag), message);
        } catch (Throwable t) {
            System.out.println("I/" + formatTag(tag) + ": " + message);
        }
    }

    public static void w(String tag, String message) {
        try {
            Log.w(formatTag(tag), message);
        } catch (Throwable t) {
            System.out.println("W/" + formatTag(tag) + ": " + message);
        }
    }

    public static void e(String tag, String message) {
        try {
            Log.e(formatTag(tag), message);
        } catch (Throwable t) {
            System.err.println("E/" + formatTag(tag) + ": " + message);
        }
    }

    public static void e(String tag, String message, Throwable throwable) {
        try {
            Log.e(formatTag(tag), message, throwable);
        } catch (Throwable t) {
            System.err.println("E/" + formatTag(tag) + ": " + message + (throwable != null ? ": " + throwable.getMessage() : ""));
        }
    }

    private static String formatTag(String tag) {
        if (tag == null || tag.trim().isEmpty()) {
            return DEFAULT_TAG;
        }
        return DEFAULT_TAG + ":" + tag;
    }
}
