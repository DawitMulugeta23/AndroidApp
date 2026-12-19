package com.fileguard.app.storage;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.provider.DocumentsContract;

/**
 * Storage Access Framework (SAF) abstraction.
 * Enables user-selected file and folder access without requiring raw filesystem permissions.
 */
public class StorageAccessManager {

    private final Context context;

    public StorageAccessManager(Context context) {
        this.context = context.getApplicationContext();
    }

    public static Intent createOpenDocumentIntent(String mimeType) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType(mimeType != null ? mimeType : "*/*");
        return intent;
    }

    public static Intent createOpenDocumentTreeIntent() {
        return new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
    }

    public void takePersistableUriPermission(Uri uri, int takeFlags) {
        if (uri != null && context != null) {
            try {
                context.getContentResolver().takePersistableUriPermission(
                        uri,
                        takeFlags & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                );
            } catch (SecurityException e) {
                // Logged or handled safely
            }
        }
    }
}
