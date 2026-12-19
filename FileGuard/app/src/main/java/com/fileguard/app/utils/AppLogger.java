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
        Log.d(formatTag(tag), message);
    }

    public static void i(String tag, String message) {
        Log.i(formatTag(tag), message);
    }

    public static void w(String tag, String message) {
        Log.w(formatTag(tag), message);
    }

    public static void e(String tag, String message) {
        Log.e(formatTag(tag), message);
    }

    public static void e(String tag, String message, Throwable throwable) {
        Log.e(formatTag(tag), message, throwable);
    }

    private static String formatTag(String tag) {
        if (tag == null || tag.trim().isEmpty()) {
            return DEFAULT_TAG;
        }
        return DEFAULT_TAG + ":" + tag;
    }
}
