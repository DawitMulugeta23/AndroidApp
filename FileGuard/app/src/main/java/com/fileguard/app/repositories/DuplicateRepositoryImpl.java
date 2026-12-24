package com.fileguard.app.repositories;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import android.os.Environment;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import android.provider.OpenableColumns;

import com.fileguard.app.database.DatabaseContract;
import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.domain.repository.DuplicateRepository;
import com.fileguard.app.models.DuplicateGroup;
import com.fileguard.app.models.FileItem;
import com.fileguard.app.models.ScanHistoryItem;
import com.fileguard.app.utils.AppLogger;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Repository implementation managing SQLite persistence for duplicate detection groups,
 * item associations, validated SHA-256 hash caching, stale-result revalidation, and scan history.
 */
public class DuplicateRepositoryImpl implements DuplicateRepository {

    private static final String TAG = "DuplicateRepositoryImpl";
    private final DatabaseHelper dbHelper;

    public enum FileValidationState {
        VALID,
        MISSING_OR_CHANGED,
        UNAVAILABLE
    }

    public interface FileValidator {
        FileValidationState validate(Context context, FileItem item);
    }

    public static final class RevalidationResult {
        private final boolean staleRemoved;
        private final Set<String> unavailableUris;

        public RevalidationResult(boolean staleRemoved, Set<String> unavailableUris) {
            this.staleRemoved = staleRemoved;
            this.unavailableUris = unavailableUris != null
                    ? Collections.unmodifiableSet(new HashSet<>(unavailableUris))
                    : Collections.emptySet();
        }

        public boolean isStaleRemoved() {
            return staleRemoved;
        }

        public Set<String> getUnavailableUris() {
            return unavailableUris;
        }
    }

    public DuplicateRepositoryImpl(DatabaseHelper dbHelper) {
        this.dbHelper = dbHelper;
    }

    @Override
    public void saveScanResults(List<DuplicateGroup> exactGroups, List<DuplicateGroup> similarGroups, int totalFilesExamined) {
        long now = System.currentTimeMillis();
        saveScanResults(exactGroups, similarGroups, totalFilesExamined, now, now);
    }

    public void saveScanResults(List<DuplicateGroup> exactGroups, List<DuplicateGroup> similarGroups,
                                int totalFilesExamined, long startedAt, long completedAt) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        db.beginTransaction();
        try {
            long totalReclaimable = 0;

            // Clear old scan groups (keep scanned_files SHA-256 cache intact!)
            db.delete(DatabaseContract.DuplicateGroupItemsTable.TABLE_NAME, null, null);
            db.delete(DatabaseContract.DuplicateGroupsTable.TABLE_NAME, null, null);

            if (exactGroups != null) {
                for (DuplicateGroup group : exactGroups) {
                    if (group == null || group.getFiles().size() < 2) continue;
                    totalReclaimable += group.getReclaimableBytes();
                    long groupId = insertGroup(db, group, completedAt);
                    insertGroupItems(db, groupId, group.getFiles());
                }
            }

            if (similarGroups != null) {
                for (DuplicateGroup group : similarGroups) {
                    if (group == null || group.getFiles().size() < 2) continue;
                    long groupId = insertGroup(db, group, completedAt);
                    insertGroupItems(db, groupId, group.getFiles());
                }
            }

            ContentValues historyValues = new ContentValues();
            historyValues.put(DatabaseContract.ScanHistoryTable.COLUMN_SCAN_STARTED_AT, startedAt);
            historyValues.put(DatabaseContract.ScanHistoryTable.COLUMN_SCAN_COMPLETED_AT, completedAt);
            historyValues.put(DatabaseContract.ScanHistoryTable.COLUMN_SCAN_STATUS, "COMPLETED");
            historyValues.put(DatabaseContract.ScanHistoryTable.COLUMN_FILES_EXAMINED, totalFilesExamined);
            historyValues.put(DatabaseContract.ScanHistoryTable.COLUMN_EXACT_GROUPS_FOUND, exactGroups != null ? exactGroups.size() : 0);
            historyValues.put(DatabaseContract.ScanHistoryTable.COLUMN_SIMILAR_GROUPS_FOUND, similarGroups != null ? similarGroups.size() : 0);
            historyValues.put(DatabaseContract.ScanHistoryTable.COLUMN_RECLAIMABLE_BYTES, totalReclaimable);

            db.insertOrThrow(DatabaseContract.ScanHistoryTable.TABLE_NAME, null, historyValues);

            db.setTransactionSuccessful();
            AppLogger.i(TAG, "Duplicate scan results saved successfully into SQLite database.");
        } catch (Exception e) {
            AppLogger.e(TAG, "Error saving scan results", e);
            String msg = e.getMessage() != null && !e.getMessage().isEmpty()
                    ? e.getMessage()
                    : e.getClass().getSimpleName();
            throw new IllegalStateException("Failed to save scan results: " + msg, e);
        } finally {
            db.endTransaction();
        }
    }

    @Override
    public List<DuplicateGroup> getGroupsByType(String groupType) {
        List<DuplicateGroup> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();

        try (Cursor cursor = db.query(
                DatabaseContract.DuplicateGroupsTable.TABLE_NAME,
                null,
                DatabaseContract.DuplicateGroupsTable.COLUMN_GROUP_TYPE + " = ?",
                new String[]{groupType}, null, null,
                DatabaseContract.DuplicateGroupsTable.COLUMN_CREATED_AT + " DESC")) {

            if (cursor != null && cursor.moveToFirst()) {
                int idCol = cursor.getColumnIndexOrThrow(DatabaseContract.DuplicateGroupsTable.COLUMN_ID);
                int hashCol = cursor.getColumnIndexOrThrow(DatabaseContract.DuplicateGroupsTable.COLUMN_GROUP_HASH);
                int methodCol = cursor.getColumnIndexOrThrow(DatabaseContract.DuplicateGroupsTable.COLUMN_COMPARISON_METHOD);
                int thresholdCol = cursor.getColumnIndexOrThrow(DatabaseContract.DuplicateGroupsTable.COLUMN_SIMILARITY_THRESHOLD);

                do {
                    long groupId = cursor.getLong(idCol);
                    String hash = cursor.getString(hashCol);
                    String method = cursor.getString(methodCol);
                    double threshold = cursor.getDouble(thresholdCol);

                    List<FileItem> groupFiles = getItemsForGroup(db, groupId);
                    if (groupFiles.size() < 2) continue;

                    double score = "EXACT".equals(groupType) ? 100.0 : computeGroupScore(groupFiles, threshold);
                    list.add(new DuplicateGroup(
                            groupId,
                            hash,
                            groupType,
                            method,
                            threshold,
                            score,
                            groupFiles
                    ));
                } while (cursor.moveToNext());
            }
        } catch (Exception e) {
            AppLogger.e(TAG, "Error loading duplicate groups: " + groupType, e);
        }
        return list;
    }

    /**
     * Checks persisted duplicate groups against the current filesystem / ContentResolver.
     * Removes only files confirmed missing or size-changed; keeps inaccessible/unmounted files
     * and returns their URIs so the UI can mark them unavailable.
     */
    public boolean revalidateSavedGroups(Context context) {
        return revalidateSavedGroupsDetailed(context).isStaleRemoved();
    }

    public RevalidationResult revalidateSavedGroupsDetailed(Context context) {
        return revalidateSavedGroupsDetailed(context, DuplicateRepositoryImpl::validateFileState);
    }

    public RevalidationResult revalidateSavedGroupsDetailed(Context context, FileValidator validator) {
        if (context == null || validator == null) {
            return new RevalidationResult(false, Collections.emptySet());
        }
        return revalidateGroupsWithValidator(this, context, validator);
    }

    public static RevalidationResult revalidateGroupsWithValidator(DuplicateRepository repository,
                                                                   Context context,
                                                                   FileValidator validator) {
        if (repository == null || validator == null) {
            return new RevalidationResult(false, Collections.emptySet());
        }
        boolean staleDetected = false;
        List<String> confirmedMissingUris = new ArrayList<>();
        Set<String> unavailableUris = new HashSet<>();

        for (String type : new String[]{"EXACT", "SIMILAR"}) {
            List<DuplicateGroup> groups = repository.getGroupsByType(type);
            for (DuplicateGroup group : groups) {
                for (FileItem item : group.getFiles()) {
                    if (item == null) continue;
                    String key = resolveItemKey(item);
                    if (key == null || key.isEmpty()) continue;
                    FileValidationState state = validator.validate(context, item);
                    if (state == FileValidationState.MISSING_OR_CHANGED) {
                        confirmedMissingUris.add(key);
                        staleDetected = true;
                    } else if (state == FileValidationState.UNAVAILABLE) {
                        unavailableUris.add(key);
                    }
                }
            }
        }

        for (String uri : confirmedMissingUris) {
            repository.deleteFileRecord(uri);
        }
        return new RevalidationResult(staleDetected, unavailableUris);
    }

    private static String resolveItemKey(FileItem item) {
        if (item.getUri() != null) {
            return item.getUri().toString();
        }
        return item.getPath();
    }

    public static FileValidationState validateFileState(Context context, FileItem item) {
        if (item == null || item.getUri() == null) return FileValidationState.UNAVAILABLE;
        Uri uri = item.getUri();
        String scheme = uri.getScheme();
        try {
            if ("file".equalsIgnoreCase(scheme) && uri.getPath() != null) {
                File f = new File(uri.getPath());
                boolean volumeMounted = !isPathOnUnmountedVolume(f);
                boolean isSharedExternal = isSharedExternalPath(context, f);
                boolean hasAllFilesAccess = hasAllFilesAccess();
                return validateLocalFileState(f, item.getSize(), hasAllFilesAccess, isSharedExternal, volumeMounted);
            }

            if ("content".equalsIgnoreCase(scheme)) {
                return validateContentUri(context, uri, item.getSize());
            }

            return FileValidationState.UNAVAILABLE;
        } catch (SecurityException se) {
            return FileValidationState.UNAVAILABLE;
        } catch (Exception e) {
            AppLogger.w(TAG, "Unable to validate file state (" + e.getClass().getSimpleName() + "); keeping entry.");
            return FileValidationState.UNAVAILABLE;
        }
    }

    /**
     * Pure validation logic for local file:// entries.
     * When All Files Access is revoked on Android 11+, File.exists() can return false
     * for ordinary shared-storage files; treat those as UNAVAILABLE rather than missing.
     */
    public static FileValidationState validateLocalFileState(File file,
                                                             long expectedSize,
                                                             boolean allFilesAccessGranted,
                                                             boolean isSharedExternalPath,
                                                             boolean isVolumeMounted) {
        if (file == null) return FileValidationState.UNAVAILABLE;
        if (!isVolumeMounted) return FileValidationState.UNAVAILABLE;

        if (!file.exists()) {
            if (isSharedExternalPath && !allFilesAccessGranted) {
                return FileValidationState.UNAVAILABLE;
            }
            return FileValidationState.MISSING_OR_CHANGED;
        }
        if (!file.isFile()) {
            return FileValidationState.MISSING_OR_CHANGED;
        }
        if (!file.canRead()) {
            return FileValidationState.UNAVAILABLE;
        }
        return file.length() == expectedSize
                ? FileValidationState.VALID
                : FileValidationState.MISSING_OR_CHANGED;
    }

    private static boolean hasAllFilesAccess() {
        try {
            return Environment.isExternalStorageManager();
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean isSharedExternalPath(Context context, File file) {
        if (file == null) return false;
        String path = file.getAbsolutePath();
        if (context != null) {
            if (isInsideDirectory(path, context.getFilesDir())
                    || isInsideDirectory(path, context.getCacheDir())) {
                return false;
            }
            try {
                File[] appExtDirs = context.getExternalFilesDirs(null);
                if (appExtDirs != null) {
                    for (File dir : appExtDirs) {
                        if (isInsideDirectory(path, dir)) return false;
                    }
                }
                File[] appCacheDirs = context.getExternalCacheDirs();
                if (appCacheDirs != null) {
                    for (File dir : appCacheDirs) {
                        if (isInsideDirectory(path, dir)) return false;
                    }
                }
            } catch (Exception ignored) {
            }
        }
        try {
            File primary = Environment.getExternalStorageDirectory();
            if (isInsideDirectory(path, primary)) return true;
        } catch (Exception ignored) {
        }
        return path.startsWith("/storage/") || path.startsWith("/sdcard/");
    }

    private static boolean isInsideDirectory(String filePath, File dir) {
        if (filePath == null || dir == null) return false;
        String dirPath = dir.getAbsolutePath();
        if (!dirPath.endsWith(File.separator)) {
            dirPath = dirPath + File.separator;
        }
        return filePath.equals(dir.getAbsolutePath()) || filePath.startsWith(dirPath);
    }

    private static FileValidationState validateContentUri(Context context, Uri uri, long expectedSize) {
        ContentResolver resolver = context.getContentResolver();
        String authority = uri.getAuthority();
        boolean isMediaStore = authority != null &&
                (MediaStore.AUTHORITY.equalsIgnoreCase(authority) || authority.toLowerCase().startsWith("media"));

        String[] projection = isMediaStore
                ? new String[]{OpenableColumns.SIZE}
                : new String[]{DocumentsContract.Document.COLUMN_SIZE};

        try {
            if (isMediaStore && !isPrimaryExternalMounted()) {
                return FileValidationState.UNAVAILABLE;
            }
            try (Cursor cursor = resolver.query(uri, projection, null, null, null)) {
                if (cursor == null) {
                    return FileValidationState.UNAVAILABLE;
                }
                if (!cursor.moveToFirst()) {
                    return FileValidationState.MISSING_OR_CHANGED;
                }
                int sizeCol = cursor.getColumnIndex(projection[0]);
                if (sizeCol != -1 && !cursor.isNull(sizeCol)) {
                    long actualSize = cursor.getLong(sizeCol);
                    if (actualSize >= 0 && actualSize != expectedSize) {
                        return FileValidationState.MISSING_OR_CHANGED;
                    }
                }
                return FileValidationState.VALID;
            }
        } catch (SecurityException se) {
            return FileValidationState.UNAVAILABLE;
        } catch (Exception e) {
            AppLogger.w(TAG, "ContentResolver validation error (" + e.getClass().getSimpleName() + "); keeping entry.");
            return FileValidationState.UNAVAILABLE;
        }
    }

    private static boolean isPrimaryExternalMounted() {
        try {
            String state = Environment.getExternalStorageState();
            return Environment.MEDIA_MOUNTED.equals(state) || Environment.MEDIA_MOUNTED_READ_ONLY.equals(state);
        } catch (Exception e) {
            return true;
        }
    }

    private static boolean isPathOnUnmountedVolume(File file) {
        try {
            String state = Environment.getExternalStorageState(file);
            if (state != null && !Environment.MEDIA_MOUNTED.equals(state)
                    && !Environment.MEDIA_MOUNTED_READ_ONLY.equals(state)) {
                return true;
            }
        } catch (IllegalArgumentException ignored) {
            // Path is outside known external storage; if under /storage/<removable>, verify mount root
        } catch (Exception ignored) {
        }
        String abs = file.getAbsolutePath();
        if (abs.startsWith("/storage/")) {
            String[] parts = abs.split("/");
            if (parts.length >= 3 && !"emulated".equals(parts[2]) && !"self".equals(parts[2])) {
                File volumeRoot = new File("/storage/" + parts[2]);
                if (!volumeRoot.exists() || !volumeRoot.canRead()) {
                    return true;
                }
            }
        }
        return false;
    }

    private double computeGroupScore(List<FileItem> files, double fallback) {
        if (files == null || files.size() < 2) return fallback;
        double sum = 0.0;
        int count = 0;
        for (int i = 1; i < files.size(); i++) {
            sum += files.get(i).getSimilarityScore();
            count++;
        }
        return count > 0 ? (sum / count) : fallback;
    }

    @Override
    public List<ScanHistoryItem> getScanHistory() {
        List<ScanHistoryItem> history = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();

        try (Cursor cursor = db.query(
                DatabaseContract.ScanHistoryTable.TABLE_NAME,
                null, null, null, null, null,
                DatabaseContract.ScanHistoryTable.COLUMN_SCAN_COMPLETED_AT + " DESC")) {

            if (cursor != null && cursor.moveToFirst()) {
                int idCol = cursor.getColumnIndexOrThrow(DatabaseContract.ScanHistoryTable.COLUMN_ID);
                int startCol = cursor.getColumnIndexOrThrow(DatabaseContract.ScanHistoryTable.COLUMN_SCAN_STARTED_AT);
                int endCol = cursor.getColumnIndexOrThrow(DatabaseContract.ScanHistoryTable.COLUMN_SCAN_COMPLETED_AT);
                int statusCol = cursor.getColumnIndexOrThrow(DatabaseContract.ScanHistoryTable.COLUMN_SCAN_STATUS);
                int filesCol = cursor.getColumnIndexOrThrow(DatabaseContract.ScanHistoryTable.COLUMN_FILES_EXAMINED);
                int exactCol = cursor.getColumnIndexOrThrow(DatabaseContract.ScanHistoryTable.COLUMN_EXACT_GROUPS_FOUND);
                int similarCol = cursor.getColumnIndexOrThrow(DatabaseContract.ScanHistoryTable.COLUMN_SIMILAR_GROUPS_FOUND);
                int recCol = cursor.getColumnIndexOrThrow(DatabaseContract.ScanHistoryTable.COLUMN_RECLAIMABLE_BYTES);

                do {
                    history.add(new ScanHistoryItem(
                            cursor.getLong(idCol),
                            cursor.getLong(startCol),
                            cursor.getLong(endCol),
                            cursor.getString(statusCol),
                            cursor.getInt(filesCol),
                            cursor.getInt(exactCol),
                            cursor.getInt(similarCol),
                            cursor.getLong(recCol)
                    ));
                } while (cursor.moveToNext());
            }
        } catch (Exception e) {
            AppLogger.e(TAG, "Error loading scan history", e);
        }
        return history;
    }

    @Override
    public void clearAllGroups() {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        db.delete(DatabaseContract.DuplicateGroupItemsTable.TABLE_NAME, null, null);
        db.delete(DatabaseContract.DuplicateGroupsTable.TABLE_NAME, null, null);
    }

    @Override
    public void deleteFileRecord(String documentUri) {
        removeFileFromGroups(documentUri);
    }

    /**
     * Removes a deleted/stale file from group associations and cached hashes,
     * pruning any group that drops below 2 files and updating remaining savings totals.
     */
    public void removeFileFromGroups(String documentUri) {
        if (documentUri == null || documentUri.isEmpty()) return;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        db.beginTransaction();
        try {
            long fileId = -1;
            try (Cursor c = db.query(
                    DatabaseContract.ScannedFilesTable.TABLE_NAME,
                    new String[]{DatabaseContract.ScannedFilesTable.COLUMN_ID},
                    DatabaseContract.ScannedFilesTable.COLUMN_DOCUMENT_URI + " = ?",
                    new String[]{documentUri}, null, null, null)) {
                if (c != null && c.moveToFirst()) {
                    fileId = c.getLong(0);
                }
            }

            if (fileId != -1) {
                db.delete(DatabaseContract.DuplicateGroupItemsTable.TABLE_NAME,
                        DatabaseContract.DuplicateGroupItemsTable.COLUMN_SCANNED_FILE_ID + " = ?",
                        new String[]{String.valueOf(fileId)});
                db.delete(DatabaseContract.ScannedFilesTable.TABLE_NAME,
                        DatabaseContract.ScannedFilesTable.COLUMN_ID + " = ?",
                        new String[]{String.valueOf(fileId)});
            }

            // Recompute remaining groups & prune groups with < 2 members
            List<Long> allGroupIds = new ArrayList<>();
            try (Cursor gc = db.query(
                    DatabaseContract.DuplicateGroupsTable.TABLE_NAME,
                    new String[]{DatabaseContract.DuplicateGroupsTable.COLUMN_ID},
                    null, null, null, null, null)) {
                if (gc != null) {
                    while (gc.moveToNext()) allGroupIds.add(gc.getLong(0));
                }
            }

            for (long groupId : allGroupIds) {
                List<FileItem> remaining = getItemsForGroup(db, groupId);
                if (remaining.size() < 2) {
                    db.delete(DatabaseContract.DuplicateGroupItemsTable.TABLE_NAME,
                            DatabaseContract.DuplicateGroupItemsTable.COLUMN_DUPLICATE_GROUP_ID + " = ?",
                            new String[]{String.valueOf(groupId)});
                    db.delete(DatabaseContract.DuplicateGroupsTable.TABLE_NAME,
                            DatabaseContract.DuplicateGroupsTable.COLUMN_ID + " = ?",
                            new String[]{String.valueOf(groupId)});
                } else {
                    long savings = 0;
                    for (int i = 1; i < remaining.size(); i++) {
                        savings += remaining.get(i).getSize();
                    }
                    ContentValues upd = new ContentValues();
                    upd.put(DatabaseContract.DuplicateGroupsTable.COLUMN_FILE_COUNT, remaining.size());
                    upd.put(DatabaseContract.DuplicateGroupsTable.COLUMN_TOTAL_SAVINGS_BYTES, savings);
                    db.update(DatabaseContract.DuplicateGroupsTable.TABLE_NAME, upd,
                            DatabaseContract.DuplicateGroupsTable.COLUMN_ID + " = ?",
                            new String[]{String.valueOf(groupId)});
                }
            }
            db.setTransactionSuccessful();
        } catch (Exception e) {
            AppLogger.e(TAG, "Error removing file from duplicate groups: " + documentUri, e);
        } finally {
            db.endTransaction();
        }
    }

    @Override
    public String getCachedHash(String documentUri, long fileSize, long lastModified) {
        if (documentUri == null) return null;
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor cursor = db.query(
                DatabaseContract.ScannedFilesTable.TABLE_NAME,
                new String[]{DatabaseContract.ScannedFilesTable.COLUMN_SHA256_HASH,
                        DatabaseContract.ScannedFilesTable.COLUMN_FILE_SIZE,
                        DatabaseContract.ScannedFilesTable.COLUMN_LAST_MODIFIED},
                DatabaseContract.ScannedFilesTable.COLUMN_DOCUMENT_URI + " = ?",
                new String[]{documentUri}, null, null, null)) {

            if (cursor != null && cursor.moveToFirst()) {
                long cachedSize = cursor.getLong(cursor.getColumnIndexOrThrow(DatabaseContract.ScannedFilesTable.COLUMN_FILE_SIZE));
                long cachedMod = cursor.getLong(cursor.getColumnIndexOrThrow(DatabaseContract.ScannedFilesTable.COLUMN_LAST_MODIFIED));
                String hash = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseContract.ScannedFilesTable.COLUMN_SHA256_HASH));

                if (cachedSize == fileSize && cachedMod == lastModified && hash != null && !hash.isEmpty()) {
                    return hash;
                }
            }
        } catch (Exception e) {
            AppLogger.e(TAG, "Error reading cached hash for " + documentUri, e);
        }
        return null;
    }

    @Override
    public void cacheFileHash(String documentUri, String fileName, String mimeType, String extension, long fileSize, String sha256Hash, long lastModified) {
        if (documentUri == null || sha256Hash == null) return;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        try {
            long existingId = findScannedFileId(db, documentUri);
            ContentValues values = new ContentValues();
            values.put(DatabaseContract.ScannedFilesTable.COLUMN_DOCUMENT_URI, documentUri);
            values.put(DatabaseContract.ScannedFilesTable.COLUMN_DISPLAY_NAME, fileName != null ? fileName : "file");
            values.put(DatabaseContract.ScannedFilesTable.COLUMN_MIME_TYPE, mimeType);
            values.put(DatabaseContract.ScannedFilesTable.COLUMN_EXTENSION, extension);
            values.put(DatabaseContract.ScannedFilesTable.COLUMN_FILE_SIZE, fileSize);
            values.put(DatabaseContract.ScannedFilesTable.COLUMN_SHA256_HASH, sha256Hash);
            values.put(DatabaseContract.ScannedFilesTable.COLUMN_LAST_MODIFIED, lastModified);
            values.put(DatabaseContract.ScannedFilesTable.COLUMN_SCAN_STATUS, "HASHED");
            values.put(DatabaseContract.ScannedFilesTable.COLUMN_LAST_SCANNED_AT, System.currentTimeMillis());

            if (existingId != -1) {
                db.update(DatabaseContract.ScannedFilesTable.TABLE_NAME, values,
                        DatabaseContract.ScannedFilesTable.COLUMN_ID + " = ?",
                        new String[]{String.valueOf(existingId)});
            } else {
                db.insert(DatabaseContract.ScannedFilesTable.TABLE_NAME, null, values);
            }
        } catch (Exception e) {
            AppLogger.e(TAG, "Error caching SHA-256 hash for " + documentUri, e);
        }
    }

    private long insertGroup(SQLiteDatabase db, DuplicateGroup group, long timestamp) {
        ContentValues values = new ContentValues();
        values.put(DatabaseContract.DuplicateGroupsTable.COLUMN_GROUP_HASH, group.getGroupHash());
        values.put(DatabaseContract.DuplicateGroupsTable.COLUMN_GROUP_TYPE, group.getGroupType());
        values.put(DatabaseContract.DuplicateGroupsTable.COLUMN_COMPARISON_METHOD, group.getComparisonMethod());
        values.put(DatabaseContract.DuplicateGroupsTable.COLUMN_SIMILARITY_THRESHOLD, group.getSimilarityThreshold());
        values.put(DatabaseContract.DuplicateGroupsTable.COLUMN_FILE_COUNT, group.getFiles().size());
        values.put(DatabaseContract.DuplicateGroupsTable.COLUMN_TOTAL_SAVINGS_BYTES, group.getReclaimableBytes());
        values.put(DatabaseContract.DuplicateGroupsTable.COLUMN_CREATED_AT, timestamp);
        values.put(DatabaseContract.DuplicateGroupsTable.COLUMN_LAST_DETECTED_AT, timestamp);

        return db.insertOrThrow(DatabaseContract.DuplicateGroupsTable.TABLE_NAME, null, values);
    }

    private void insertGroupItems(SQLiteDatabase db, long groupId, List<FileItem> files) {
        if (files == null) return;
        for (FileItem item : files) {
            if (item == null || item.getUri() == null) continue;
            long scannedFileId = insertOrGetScannedFile(db, item);
            ContentValues itemValues = new ContentValues();
            itemValues.put(DatabaseContract.DuplicateGroupItemsTable.COLUMN_DUPLICATE_GROUP_ID, groupId);
            itemValues.put(DatabaseContract.DuplicateGroupItemsTable.COLUMN_SCANNED_FILE_ID, scannedFileId);
            itemValues.put(DatabaseContract.DuplicateGroupItemsTable.COLUMN_SIMILARITY_SCORE, item.getSimilarityScore());
            db.insertOrThrow(DatabaseContract.DuplicateGroupItemsTable.TABLE_NAME, null, itemValues);
        }
    }

    /**
     * Upserts scanned file metadata WITHOUT wiping an already-cached SHA-256 hash.
     */
    private long insertOrGetScannedFile(SQLiteDatabase db, FileItem item) {
        String uriStr = item.getUri().toString();
        long existingId = findScannedFileId(db, uriStr);

        ContentValues values = new ContentValues();
        values.put(DatabaseContract.ScannedFilesTable.COLUMN_DOCUMENT_URI, uriStr);
        values.put(DatabaseContract.ScannedFilesTable.COLUMN_DISPLAY_NAME, item.getName() != null ? item.getName() : "file");
        values.put(DatabaseContract.ScannedFilesTable.COLUMN_MIME_TYPE, item.getMimeType());
        values.put(DatabaseContract.ScannedFilesTable.COLUMN_EXTENSION, item.getExtension());
        values.put(DatabaseContract.ScannedFilesTable.COLUMN_FILE_SIZE, item.getSize());
        values.put(DatabaseContract.ScannedFilesTable.COLUMN_LAST_MODIFIED, item.getLastModified());
        values.put(DatabaseContract.ScannedFilesTable.COLUMN_LAST_SCANNED_AT, System.currentTimeMillis());

        if (existingId != -1) {
            db.update(DatabaseContract.ScannedFilesTable.TABLE_NAME, values,
                    DatabaseContract.ScannedFilesTable.COLUMN_ID + " = ?",
                    new String[]{String.valueOf(existingId)});
            return existingId;
        }
        values.put(DatabaseContract.ScannedFilesTable.COLUMN_SCAN_STATUS, "SCANNED");
        return db.insertOrThrow(DatabaseContract.ScannedFilesTable.TABLE_NAME, null, values);
    }

    private long findScannedFileId(SQLiteDatabase db, String uriStr) {
        try (Cursor c = db.query(
                DatabaseContract.ScannedFilesTable.TABLE_NAME,
                new String[]{DatabaseContract.ScannedFilesTable.COLUMN_ID},
                DatabaseContract.ScannedFilesTable.COLUMN_DOCUMENT_URI + " = ?",
                new String[]{uriStr}, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                return c.getLong(0);
            }
        }
        return -1;
    }

    private List<FileItem> getItemsForGroup(SQLiteDatabase db, long groupId) {
        List<FileItem> list = new ArrayList<>();
        String query = "SELECT sf.*, dgi." + DatabaseContract.DuplicateGroupItemsTable.COLUMN_SIMILARITY_SCORE + " as item_score FROM " +
                DatabaseContract.ScannedFilesTable.TABLE_NAME + " sf " +
                "INNER JOIN " + DatabaseContract.DuplicateGroupItemsTable.TABLE_NAME + " dgi " +
                "ON sf." + DatabaseContract.ScannedFilesTable.COLUMN_ID + " = dgi." + DatabaseContract.DuplicateGroupItemsTable.COLUMN_SCANNED_FILE_ID + " " +
                "WHERE dgi." + DatabaseContract.DuplicateGroupItemsTable.COLUMN_DUPLICATE_GROUP_ID + " = ?";

        try (Cursor cursor = db.rawQuery(query, new String[]{String.valueOf(groupId)})) {
            if (cursor != null && cursor.moveToFirst()) {
                int idCol = cursor.getColumnIndexOrThrow(DatabaseContract.ScannedFilesTable.COLUMN_ID);
                int uriCol = cursor.getColumnIndexOrThrow(DatabaseContract.ScannedFilesTable.COLUMN_DOCUMENT_URI);
                int nameCol = cursor.getColumnIndexOrThrow(DatabaseContract.ScannedFilesTable.COLUMN_DISPLAY_NAME);
                int mimeCol = cursor.getColumnIndexOrThrow(DatabaseContract.ScannedFilesTable.COLUMN_MIME_TYPE);
                int sizeCol = cursor.getColumnIndexOrThrow(DatabaseContract.ScannedFilesTable.COLUMN_FILE_SIZE);
                int dateCol = cursor.getColumnIndexOrThrow(DatabaseContract.ScannedFilesTable.COLUMN_LAST_MODIFIED);
                int scoreCol = cursor.getColumnIndexOrThrow("item_score");

                do {
                    String uriStr = cursor.getString(uriCol);
                    Uri uri = Uri.parse(uriStr);
                    String path = ("file".equalsIgnoreCase(uri.getScheme()) && uri.getPath() != null)
                            ? uri.getPath()
                            : uriStr;
                    Uri parentUri = null;
                    if ("file".equalsIgnoreCase(uri.getScheme()) && uri.getPath() != null) {
                        File parent = new File(uri.getPath()).getParentFile();
                        if (parent != null) parentUri = Uri.fromFile(parent);
                    }
                    FileItem item = new FileItem(
                            String.valueOf(cursor.getLong(idCol)),
                            cursor.getString(nameCol),
                            uri,
                            parentUri,
                            path,
                            cursor.getLong(sizeCol),
                            cursor.getString(mimeCol),
                            cursor.getLong(dateCol),
                            false
                    );
                    item.setSimilarityScore(cursor.getDouble(scoreCol));
                    list.add(item);
                } while (cursor.moveToNext());
            }
        }
        return list;
    }
}
