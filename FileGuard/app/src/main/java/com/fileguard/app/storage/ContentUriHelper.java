package com.fileguard.app.storage;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;

import java.io.InputStream;
import java.io.OutputStream;

/**
 * Utility for performing safe stream I/O and metadata querying directly on Content URIs.
 */
public class ContentUriHelper {

    public static String getFileName(Context context, Uri uri) {
        String result = null;
        if ("content".equals(uri.getScheme())) {
            try (Cursor cursor = context.getContentResolver().query(uri, null, null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    int nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                    if (nameIndex != -1) {
                        result = cursor.getString(nameIndex);
                    }
                }
            } catch (Exception ignored) {
            }
        }
        if (result == null) {
            result = uri.getPath();
            if (result != null) {
                int cut = result.lastIndexOf('/');
                if (cut != -1) {
                    result = result.substring(cut + 1);
                }
            }
        }
        return result != null ? result : "file";
    }

    public static InputStream openInputStream(Context context, Uri uri) throws Exception {
        ContentResolver resolver = context.getContentResolver();
        return resolver.openInputStream(uri);
    }

    public static OutputStream openOutputStream(Context context, Uri uri) throws Exception {
        ContentResolver resolver = context.getContentResolver();
        return resolver.openOutputStream(uri);
    }
}
