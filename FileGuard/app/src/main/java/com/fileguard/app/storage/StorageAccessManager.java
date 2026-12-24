package com.fileguard.app.storage;

import android.content.Context;
import android.content.Intent;
import android.content.UriPermission;
import android.net.Uri;

import com.fileguard.app.utils.AppLogger;

import java.util.ArrayList;
import java.util.List;

/**
 * Storage Access Framework (SAF) abstraction.
 * Enables user-selected file and folder access, URI permission persistence, and volume routing.
 */
public class StorageAccessManager {

    private static final String TAG = "StorageAccessManager";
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
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
                | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        return intent;
    }

    public static Intent createOpenDocumentTreeIntent(Uri initialUri) {
        Intent intent = createOpenDocumentTreeIntent();
        if (initialUri != null) {
            intent.putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI, initialUri);
        }
        return intent;
    }

    public void takePersistableUriPermission(Uri uri, int takeFlags) {
        if (uri != null && context != null) {
            try {
                context.getContentResolver().takePersistableUriPermission(
                        uri,
                        takeFlags & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                );
                AppLogger.i(TAG, "Successfully persisted SAF URI permission for: " + uri);
            } catch (SecurityException e) {
                AppLogger.e(TAG, "Failed to persist SAF URI permission", e);
            }
        }
    }

    public List<Uri> getPersistedTreeUris() {
        List<Uri> uris = new ArrayList<>();
        if (context == null) return uris;
        try {
            List<UriPermission> persisted = context.getContentResolver().getPersistedUriPermissions();
            for (UriPermission p : persisted) {
                if (p.isReadPermission()) {
                    uris.add(p.getUri());
                }
            }
        } catch (Exception e) {
            AppLogger.e(TAG, "Error fetching persisted URI permissions", e);
        }
        return uris;
    }
}
