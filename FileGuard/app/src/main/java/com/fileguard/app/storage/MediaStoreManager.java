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

        boolean isFilesCollection = collectionUri != null
                && collectionUri.toString().equals(MediaStore.Files.getContentUri("external").toString());

        String[] projection = isFilesCollection
                ? new String[]{
                        MediaStore.MediaColumns._ID,
                        MediaStore.MediaColumns.DISPLAY_NAME,
                        MediaStore.MediaColumns.SIZE,
                        MediaStore.MediaColumns.MIME_TYPE,
                        MediaStore.MediaColumns.DATE_MODIFIED,
                        MediaStore.MediaColumns.DATA,
                        MediaStore.Files.FileColumns.MEDIA_TYPE
                }
                : new String[]{
                        MediaStore.MediaColumns._ID,
                        MediaStore.MediaColumns.DISPLAY_NAME,
                        MediaStore.MediaColumns.SIZE,
                        MediaStore.MediaColumns.MIME_TYPE,
                        MediaStore.MediaColumns.DATE_MODIFIED,
                        MediaStore.MediaColumns.DATA
                };

        try (Cursor cursor = resolver.query(collectionUri, projection, selection, selectionArgs, MediaStore.MediaColumns.DATE_MODIFIED + " DESC")) {
            if (cursor != null && cursor.moveToFirst()) {
                int idCol = cursor.getColumnIndex(MediaStore.MediaColumns._ID);
                int nameCol = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME);
                int sizeCol = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE);
                int mimeCol = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE);
                int dateCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED);
                int dataCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATA);
                int mediaTypeCol = isFilesCollection ? cursor.getColumnIndex(MediaStore.Files.FileColumns.MEDIA_TYPE) : -1;

                do {
                    if (idCol == -1 || cursor.isNull(idCol)) continue;
                    long id = cursor.getLong(idCol);
                    String rawName = (nameCol != -1 && !cursor.isNull(nameCol)) ? cursor.getString(nameCol) : null;
                    long size = (sizeCol != -1 && !cursor.isNull(sizeCol)) ? cursor.getLong(sizeCol) : 0L;
                    String rawMime = (mimeCol != -1 && !cursor.isNull(mimeCol)) ? cursor.getString(mimeCol) : null;
                    long date = (dateCol != -1 && !cursor.isNull(dateCol)) ? cursor.getLong(dateCol) : 0L;
                    String dataPath = (dataCol != -1 && !cursor.isNull(dataCol)) ? cursor.getString(dataCol) : null;

                    if (dataPath != null && !dataPath.isEmpty() && new java.io.File(dataPath).isDirectory()) {
                        continue;
                    }
                    // On Android 11+ scoped storage where File.isDirectory() may return false,
                    // skip MediaStore.Files directory-like entries (no media type, no MIME, 0 bytes, no extension).
                    if (isFilesCollection && mediaTypeCol != -1 && !cursor.isNull(mediaTypeCol)
                            && cursor.getInt(mediaTypeCol) == MediaStore.Files.FileColumns.MEDIA_TYPE_NONE
                            && (rawMime == null || rawMime.isEmpty())
                            && size == 0L
                            && (rawName == null || !rawName.contains("."))) {
                        continue;
                    }

                    String resolvedName;
                    if (rawName != null && !rawName.isEmpty()) {
                        resolvedName = rawName;
                    } else if (dataPath != null && !dataPath.isEmpty()) {
                        int slash = dataPath.lastIndexOf('/');
                        resolvedName = (slash >= 0 && slash < dataPath.length() - 1) ? dataPath.substring(slash + 1) : dataPath;
                    } else {
                        resolvedName = "Unknown";
                    }

                    String resolvedMime = rawMime;
                    if (resolvedMime == null || resolvedMime.isEmpty()) {
                        int dot = resolvedName.lastIndexOf('.');
                        if (dot >= 0 && dot < resolvedName.length() - 1) {
                            String ext = resolvedName.substring(dot + 1).toLowerCase(java.util.Locale.getDefault());
                            resolvedMime = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
                        }
                        if (resolvedMime == null || resolvedMime.isEmpty()) {
                            resolvedMime = "application/octet-stream";
                        }
                    }

                    Uri fileUri = Uri.withAppendedPath(collectionUri, String.valueOf(id));
                    String resolvedPath = (dataPath != null && !dataPath.isEmpty()) ? dataPath : fileUri.toString();
                    fileItems.add(new FileItem(
                            String.valueOf(id),
                            resolvedName,
                            fileUri,
                            resolvedPath,
                            size,
                            resolvedMime,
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
        Set<String> seenKeys = new HashSet<>();

        // Query Files.getContentUri("external") first for general document/archive/pdf/apk support
        addUniqueFiles(allFiles, seenKeys, queryMediaFiles(MediaStore.Files.getContentUri("external"), null, null));
        addUniqueFiles(allFiles, seenKeys, queryMediaFiles(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, null, null));
        addUniqueFiles(allFiles, seenKeys, queryMediaFiles(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, null, null));
        addUniqueFiles(allFiles, seenKeys, queryMediaFiles(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, null, null));
        return allFiles;
    }

    private void addUniqueFiles(List<FileItem> target, Set<String> seenKeys, List<FileItem> source) {
        if (source == null) return;
        for (FileItem item : source) {
            if (item == null) continue;
            String path = item.getPath();
            String key = (path != null && path.startsWith("/"))
                    ? "path:" + path
                    : (item.getUri() != null ? "uri:" + item.getUri().toString() : "id:" + item.getId());
            if (seenKeys.add(key)) {
                target.add(item);
            }
        }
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
