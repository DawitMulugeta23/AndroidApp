package com.fileguard.app.storage;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.MediaStore;

import com.fileguard.app.models.FileItem;
import com.fileguard.app.utils.AppLogger;

import java.util.ArrayList;
import java.util.List;

/**
 * Platform integration layer for querying media files via MediaStore ContentResolver API.
 */
public class MediaStoreManager {

    private static final String TAG = "MediaStoreManager";
    private final Context context;

    public MediaStoreManager(Context context) {
        this.context = context.getApplicationContext();
    }

    public List<FileItem> queryMediaFiles(Uri collectionUri, String selection, String[] selectionArgs) {
        List<FileItem> fileItems = new ArrayList<>();
        ContentResolver resolver = context.getContentResolver();

        String[] projection = new String[]{
                MediaStore.MediaColumns._ID,
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.SIZE,
                MediaStore.MediaColumns.MIME_TYPE,
                MediaStore.MediaColumns.DATE_MODIFIED
        };

        try (Cursor cursor = resolver.query(collectionUri, projection, selection, selectionArgs, MediaStore.MediaColumns.DATE_MODIFIED + " DESC")) {
            if (cursor != null && cursor.moveToFirst()) {
                int idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID);
                int nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME);
                int sizeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE);
                int mimeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE);
                int dateCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED);

                do {
                    long id = cursor.getLong(idCol);
                    String name = cursor.getString(nameCol);
                    long size = cursor.getLong(sizeCol);
                    String mime = cursor.getString(mimeCol);
                    long date = cursor.getLong(dateCol);

                    Uri fileUri = Uri.withAppendedPath(collectionUri, String.valueOf(id));
                    fileItems.add(new FileItem(
                            String.valueOf(id),
                            name != null ? name : "Unknown",
                            fileUri,
                            fileUri.toString(),
                            size,
                            mime,
                            date,
                            false
                    ));
                } while (cursor.moveToNext());
            }
        } catch (Exception e) {
            AppLogger.e(TAG, "Error querying MediaStore", e);
        }

        return fileItems;
    }
}
