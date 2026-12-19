package com.fileguard.app.security.passwordhouse;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.fileguard.app.utils.AppLogger;

/**
 * Utility managing clipboard copying and automatic clearing after 30 seconds to protect sensitive credentials.
 */
public class ClipboardProtectionManager {

    private static final String TAG = "ClipboardProtectionManager";
    private static final long CLEAR_DELAY_MS = 30000; // 30 seconds auto-clear

    public static void copyToClipboard(Context context, String label, String textToCopy) {
        if (context == null || textToCopy == null) return;

        try {
            ClipboardManager clipboardManager = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboardManager == null) return;

            ClipData clipData = ClipData.newPlainText(label != null ? label : "FileGuard Password", textToCopy);
            clipboardManager.setPrimaryClip(clipData);
            AppLogger.i(TAG, "Copied sensitive value to clipboard: " + label);

            // Schedule automatic clearing after 30s
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                try {
                    ClipData currentClip = clipboardManager.getPrimaryClip();
                    if (currentClip != null && currentClip.getItemCount() > 0) {
                        CharSequence currentText = currentClip.getItemAt(0).getText();
                        if (textToCopy.equals(currentText != null ? currentText.toString() : "")) {
                            clipboardManager.setPrimaryClip(ClipData.newPlainText("", ""));
                            AppLogger.i(TAG, "Auto-cleared sensitive clipboard content after 30s.");
                        }
                    }
                } catch (Exception ignored) {
                }
            }, CLEAR_DELAY_MS);

        } catch (Exception e) {
            AppLogger.e(TAG, "Error copying to clipboard", e);
        }
    }
}
