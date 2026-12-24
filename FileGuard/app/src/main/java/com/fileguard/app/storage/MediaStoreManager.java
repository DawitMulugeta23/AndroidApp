package com.fileguard.app.storage;

import android.content.ContentResolver;
import android.content.Context;
import android.database.ContentObserver;
import android.database.Cursor;
import android.net.Uri;
import android.provider.MediaStore;

import com.fileguard.app.models.FileItem;
import com.fileguard.app.utils.AppLogger;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Platform integration layer for querying media and general document files via MediaStore ContentResolver API
 * and registering ContentObservers for real-time automatic filesystem change detection.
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
                MediaStore.MediaColumns.DATE_MODIFIED,
                MediaStore.MediaColumns.DATA
        };

        try (Cursor cursor = resolver.query(collectionUri, projection, selection, selectionArgs, MediaStore.MediaColumns.DATE_MODIFIED + " DESC")) {
            if (cursor != null && cursor.moveToFirst()) {
                int idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID);
                int nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME);
                int sizeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE);
                int mimeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE);
                int dateCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED);
                int dataCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATA);

                do {
                    long id = cursor.getLong(idCol);
                    String name = cursor.getString(nameCol);
                    long size = cursor.getLong(sizeCol);
                    String mime = cursor.getString(mimeCol);
                    long date = cursor.getLong(dateCol);
                    String dataPath = dataCol != -1 ? cursor.getString(dataCol) : null;

                    Uri fileUri = Uri.withAppendedPath(collectionUri, String.valueOf(id));
                    String resolvedPath = (dataPath != null && !dataPath.isEmpty()) ? dataPath : fileUri.toString();
                    fileItems.add(new FileItem(
                            String.valueOf(id),
                            name != null ? name : "Unknown",
                            fileUri,
                            resolvedPath,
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

    public List<FileItem> queryAllDeviceFiles() {
        List<FileItem> allFiles = new ArrayList<>();
        Set<String> seenIds = new HashSet<>();

        // Query Files.getContentUri("external") first for general document/archive/pdf/apk support
        for (FileItem item : queryMediaFiles(MediaStore.Files.getContentUri("external"), null, null)) {
            if (item != null && seenIds.add(item.getId())) {
                allFiles.add(item);
            }
        }
        for (FileItem item : queryMediaFiles(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, null, null)) {
            if (item != null && seenIds.add(item.getId())) {
                allFiles.add(item);
            }
        }
        for (FileItem item : queryMediaFiles(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, null, null)) {
            if (item != null && seenIds.add(item.getId())) {
                allFiles.add(item);
            }
        }
        for (FileItem item : queryMediaFiles(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, null, null)) {
            if (item != null && seenIds.add(item.getId())) {
                allFiles.add(item);
            }
        }
        return allFiles;
    }

    public void registerContentObserver(ContentObserver observer) {
        if (observer == null) return;
        ContentResolver resolver = context.getContentResolver();
        try {
            resolver.registerContentObserver(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, observer);
            resolver.registerContentObserver(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, observer);
            resolver.registerContentObserver(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, true, observer);
            resolver.registerContentObserver(MediaStore.Files.getContentUri("external"), true, observer);
            AppLogger.i(TAG, "Registered ContentObservers for real-time automatic filesystem changes.");
        } catch (Exception e) {
            AppLogger.e(TAG, "Error registering ContentObservers", e);
        }
    }

    public void unregisterContentObserver(ContentObserver observer) {
        if (observer == null) return;
        try {
            context.getContentResolver().unregisterContentObserver(observer);
        } catch (Exception ignored) {
        }
    }
}
