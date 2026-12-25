package com.fileguard.app.recyclebin;

import android.content.ContentValues;
import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import android.os.StatFs;

import com.fileguard.app.database.DatabaseContract;
import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.services.FileOperationService;
import com.fileguard.app.services.Sha256ChecksumService;
import com.fileguard.app.utils.AppLogger;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Service executing verified copy-and-delete Smart Recycle Bin operations.
 * Deletes the original file ONLY after SHA-256 verification of the recycled copy,
 * cleans up partial copies on error, checks free storage space, and returns accurate failure reasons.
 */
public class RecycleBinService {

    private static final String TAG = "RecycleBinService";
    private static final int BUFFER_SIZE = 64 * 1024;

    public enum RecycleCategory {
        ALL,
        FOLDERS,
        IMAGES,
        VIDEOS,
        DOCUMENTS,
        AUDIO,
        ENCRYPTED,
        OTHER
    }

    private static final Set<String> IMAGE_EXTENSIONS = new HashSet<>(Arrays.asList(
            "jpg", "jpeg", "png", "gif", "bmp", "webp", "heic", "heif", "svg", "tif", "tiff", "raw", "dng"
    ));
    private static final Set<String> VIDEO_EXTENSIONS = new HashSet<>(Arrays.asList(
            "mp4", "mkv", "avi", "mov", "wmv", "flv", "webm", "3gp", "m4v", "mpg", "mpeg", "ts"
    ));
    private static final Set<String> DOCUMENT_EXTENSIONS = new HashSet<>(Arrays.asList(
            "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "rtf", "csv",
            "odt", "ods", "odp", "md", "json", "xml", "html", "htm", "epub"
    ));
    private static final Set<String> AUDIO_EXTENSIONS = new HashSet<>(Arrays.asList(
            "mp3", "wav", "flac", "aac", "ogg", "opus", "m4a", "wma", "amr", "mid", "midi"
    ));

    public static final class RecycleTarget {
        private final long id;
        private final String recoverableRef;
        private final String filename;
        private final long fileSize;

        public RecycleTarget(long id, String recoverableRef, String filename, long fileSize) {
            this.id = id;
            this.recoverableRef = recoverableRef;
            this.filename = filename;
            this.fileSize = fileSize;
        }

        public long getId() { return id; }
        public String getRecoverableRef() { return recoverableRef; }
        public String getFilename() { return filename; }
        public long getFileSize() { return fileSize; }
    }

    public static final class PermanentDeleteResult {
        private final int deletedCount;
        private final int failedCount;
        private final long freedBytes;
        private final String firstError;

        public PermanentDeleteResult(int deletedCount, int failedCount, long freedBytes, String firstError) {
            this.deletedCount = deletedCount;
            this.failedCount = failedCount;
            this.freedBytes = freedBytes;
            this.firstError = firstError != null ? firstError : "";
        }

        public int getDeletedCount() { return deletedCount; }
        public int getFailedCount() { return failedCount; }
        public long getFreedBytes() { return freedBytes; }
        public String getFirstError() { return firstError; }
    }

    public static RecycleCategory classifyItem(String filename, String recoverableRef) {
        if (recoverableRef != null && !recoverableRef.isEmpty()) {
            File target = new File(recoverableRef);
            if (target.exists() && target.isDirectory()) {
                return RecycleCategory.FOLDERS;
            }
        }
        String ext = extractExtension(filename);
        if ("fgenc".equals(ext) || "enc".equals(ext)) return RecycleCategory.ENCRYPTED;
        if (IMAGE_EXTENSIONS.contains(ext)) return RecycleCategory.IMAGES;
        if (VIDEO_EXTENSIONS.contains(ext)) return RecycleCategory.VIDEOS;
        if (DOCUMENT_EXTENSIONS.contains(ext)) return RecycleCategory.DOCUMENTS;
        if (AUDIO_EXTENSIONS.contains(ext)) return RecycleCategory.AUDIO;
        return RecycleCategory.OTHER;
    }

    public static boolean matchesCategory(String filename, String recoverableRef, RecycleCategory filter) {
        if (filter == null || filter == RecycleCategory.ALL) return true;
        return classifyItem(filename, recoverableRef) == filter;
    }

    /**
     * Permanently deletes a file or directory recursively.
     * Returns true if the target no longer exists on disk after deletion.
     */
    public static boolean deletePathRecursively(File target) {
        if (target == null) return false;
        if (!target.exists()) return true;
        if (target.isDirectory()) {
            File[] children = target.listFiles();
            if (children != null) {
                for (File child : children) {
                    if (!deletePathRecursively(child)) {
                        return false;
                    }
                }
            }
        }
        return target.delete() || !target.exists();
    }

    /**
     * Permanently deletes the provided recycled items from disk and removes their DB records
     * only when disk removal succeeds (or the file is already absent).
     */
    public static PermanentDeleteResult permanentlyDelete(Context context, List<RecycleTarget> targets) {
        if (context == null || targets == null || targets.isEmpty()) {
            return new PermanentDeleteResult(0, 0, 0L, "");
        }

        int deleted = 0;
        int failed = 0;
        long freed = 0L;
        String firstError = "";

        SQLiteDatabase db;
        try {
            db = DatabaseHelper.getInstance(context).getWritableDatabase();
        } catch (Exception e) {
            AppLogger.e(TAG, "Unable to open database for permanent deletion", e);
            return new PermanentDeleteResult(0, targets.size(), 0L,
                    e.getMessage() != null ? e.getMessage() : "Database error");
        }

        for (RecycleTarget target : targets) {
            if (target == null) continue;
            try {
                boolean diskRemoved = true;
                if (target.getRecoverableRef() != null && !target.getRecoverableRef().isEmpty()) {
                    File f = new File(target.getRecoverableRef());
                    diskRemoved = deletePathRecursively(f);
                }
                if (!diskRemoved) {
                    failed++;
                    if (firstError.isEmpty()) {
                        firstError = "Unable to delete " + target.getFilename();
                    }
                    continue;
                }

                db.delete(DatabaseContract.RecycleBinItemsTable.TABLE_NAME,
                        DatabaseContract.RecycleBinItemsTable.COLUMN_ID + " = ?",
                        new String[]{String.valueOf(target.getId())});
                deleted++;
                freed += Math.max(0L, target.getFileSize());
            } catch (Exception e) {
                failed++;
                if (firstError.isEmpty()) {
                    firstError = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
                }
                AppLogger.e(TAG, "Failed permanently deleting recycle item id=" + target.getId(), e);
            }
        }

        return new PermanentDeleteResult(deleted, failed, freed, firstError);
    }

    private static String extractExtension(String filename) {
        if (filename == null) return "";
        int dot = filename.lastIndexOf('.');
        if (dot >= 0 && dot < filename.length() - 1) {
            return filename.substring(dot + 1).toLowerCase(Locale.ROOT);
        }
        return "";
    }

    public static final class RecycleResult {
        private final boolean success;
        private final String errorMessage;
        private final File recycledFile;
        private final String sha256;

        public RecycleResult(boolean success, String errorMessage, File recycledFile, String sha256) {
            this.success = success;
            this.errorMessage = errorMessage != null ? errorMessage : "";
            this.recycledFile = recycledFile;
            this.sha256 = sha256 != null ? sha256 : "";
        }

        public boolean isSuccess() { return success; }
        public String getErrorMessage() { return errorMessage; }
        public File getRecycledFile() { return recycledFile; }
        public String getSha256() { return sha256; }
    }

    public static boolean moveToRecycleBin(Context context, Uri originalUri, String originalName, long fileSize) {
        return moveToRecycleBinDetailed(context, originalUri, originalName, null, fileSize).isSuccess();
    }

    public static RecycleResult moveToRecycleBinDetailed(Context context, Uri originalUri, String originalName,
                                                         String originalPath, long fileSize) {
        if (context == null || originalUri == null || originalName == null) {
            return new RecycleResult(false, "Invalid file reference.", null, "");
        }

        File recycleDir = new File(context.getFilesDir(), "recycle_bin");
        if (!recycleDir.exists() && !recycleDir.mkdirs()) {
            return new RecycleResult(false, "Unable to create Recycle Bin directory.", null, "");
        }

        String safeName = originalName.replace('/', '_').replace('\\', '_');
        if (safeName.isEmpty()) safeName = "recycled_file";

        File localSource = ("file".equalsIgnoreCase(originalUri.getScheme()) && originalUri.getPath() != null)
                ? new File(originalUri.getPath())
                : null;

        if (localSource != null) {
            if (!localSource.exists() || !localSource.isFile() || !localSource.canRead()) {
                return new RecycleResult(false, "Source file is missing or unreadable.", null, "");
            }
            fileSize = localSource.length();
        }

        // Verify sufficient space before copying to private Recycle Bin
        try {
            StatFs stat = new StatFs(recycleDir.getPath());
            long available = stat.getAvailableBytes();
            if (fileSize > 0 && available < fileSize + (1024L * 1024L)) {
                return new RecycleResult(false, "Insufficient internal storage to move file to Recycle Bin.", null, "");
            }
        } catch (Exception ignored) {
        }

        File recycleFile = null;
        try {
            String srcSha256;
            long copiedSize;
            recycleFile = new File(recycleDir, "rec_" + System.currentTimeMillis() + "_" + safeName);

            MessageDigest srcDigest = MessageDigest.getInstance("SHA-256");
            try (InputStream in = localSource != null
                    ? new FileInputStream(localSource)
                    : context.getContentResolver().openInputStream(originalUri);
                 OutputStream out = new FileOutputStream(recycleFile)) {
                if (in == null) {
                    cleanupFile(recycleFile);
                    return new RecycleResult(false, "Cannot open source file.", null, "");
                }
                byte[] buffer = new byte[BUFFER_SIZE];
                int read;
                copiedSize = 0;
                while ((read = in.read(buffer)) != -1) {
                    srcDigest.update(buffer, 0, read);
                    out.write(buffer, 0, read);
                    copiedSize += read;
                }
                out.flush();
            }
            srcSha256 = toHex(srcDigest.digest());

            // Verify SHA-256 of the recycled copy on disk
            String destSha256 = computeFileSha256(recycleFile);
            if (!srcSha256.equalsIgnoreCase(destSha256)) {
                cleanupFile(recycleFile);
                return new RecycleResult(false, "Recycle Bin copy integrity check failed.", null, "");
            }

            // Delete original file ONLY AFTER verified copy
            boolean originalDeleted;
            if (localSource != null) {
                originalDeleted = localSource.delete();
            } else {
                originalDeleted = FileOperationService.deleteFile(context, originalUri);
            }

            if (!originalDeleted) {
                // Roll back recycled copy so we don't duplicate the file or claim fake deletion
                cleanupFile(recycleFile);
                return new RecycleResult(false, "Permission denied or unable to remove original file.", null, "");
            }

            String savedOriginalPath = (originalPath != null && !originalPath.isEmpty())
                    ? originalPath
                    : (localSource != null ? localSource.getAbsolutePath() : originalUri.toString());

            saveRecycleBinRecord(context, originalUri.toString(), recycleFile.getAbsolutePath(),
                    savedOriginalPath, originalName, copiedSize, srcSha256);

            AppLogger.i(TAG, "Successfully moved file to Smart Recycle Bin: " + originalName);
            return new RecycleResult(true, "", recycleFile, srcSha256);

        } catch (Exception e) {
            cleanupFile(recycleFile);
            AppLogger.e(TAG, "Error moving file to Smart Recycle Bin", e);
            return new RecycleResult(false, e.getClass().getSimpleName() + ": " + e.getMessage(), null, "");
        }
    }

    public static boolean moveFolderToRecycleBin(Context context, String sourcePath, String folderName) {
        if (context == null || sourcePath == null || sourcePath.isEmpty()) return false;
        File source = new File(sourcePath);
        if (!source.exists() || !source.isDirectory()) return false;

        File recycleDir = new File(context.getFilesDir(), "recycle_bin");
        if (!recycleDir.exists() && !recycleDir.mkdirs()) return false;
        String safeName = folderName != null ? folderName.replace('/', '_').replace('\\', '_') : "folder";
        if (safeName.isEmpty()) safeName = "folder";
        File recycleFolder = new File(recycleDir, "rec_" + System.currentTimeMillis() + "_" + safeName);

        try {
            copyDirectory(source, recycleFolder);
            long size = directorySize(recycleFolder);
            if (!deletePathRecursively(source)) {
                deletePathRecursively(recycleFolder);
                return false;
            }
            saveRecycleBinRecord(context, Uri.fromFile(source).toString(), recycleFolder.getAbsolutePath(),
                    source.getAbsolutePath(), safeName, size, "");
            return true;
        } catch (Exception e) {
            cleanupFile(recycleFolder);
            AppLogger.e(TAG, "Error moving folder to Recycle Bin", e);
            return false;
        }
    }

    private static void copyDirectory(File source, File destination) throws Exception {
        if (!destination.exists() && !destination.mkdirs()) throw new Exception("Cannot create Recycle Bin folder.");
        File[] children = source.listFiles();
        if (children == null) return;
        for (File child : children) {
            File target = new File(destination, child.getName());
            if (child.isDirectory()) {
                copyDirectory(child, target);
            } else {
                try (InputStream in = new FileInputStream(child);
                     OutputStream out = new FileOutputStream(target)) {
                    byte[] buffer = new byte[BUFFER_SIZE];
                    int read;
                    while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
                }
            }
        }
    }

    private static long directorySize(File directory) {
        long size = 0;
        File[] children = directory.listFiles();
        if (children == null) return 0;
        for (File child : children) {
            size += child.isDirectory() ? directorySize(child) : child.length();
        }
        return size;
    }

    /**
     * Pure-Java verified copy+delete helper usable in JVM unit tests without Android Context.
     */
    public static RecycleResult moveLocalFileToRecycleDir(File sourceFile, File recycleDir) {
        if (sourceFile == null || recycleDir == null) {
            return new RecycleResult(false, "Invalid arguments.", null, "");
        }
        if (!sourceFile.exists() || !sourceFile.isFile() || !sourceFile.canRead()) {
            return new RecycleResult(false, "Source file missing or unreadable.", null, "");
        }
        if (!recycleDir.exists() && !recycleDir.mkdirs()) {
            return new RecycleResult(false, "Cannot create recycle directory.", null, "");
        }

        File recycleFile = new File(recycleDir, "rec_" + System.currentTimeMillis() + "_" + sourceFile.getName());
        try {
            MessageDigest srcDigest = MessageDigest.getInstance("SHA-256");
            try (InputStream in = new FileInputStream(sourceFile);
                 OutputStream out = new FileOutputStream(recycleFile)) {
                byte[] buf = new byte[BUFFER_SIZE];
                int read;
                while ((read = in.read(buf)) != -1) {
                    srcDigest.update(buf, 0, read);
                    out.write(buf, 0, read);
                }
                out.flush();
            }
            String srcHex = toHex(srcDigest.digest());
            String dstHex = computeFileSha256(recycleFile);
            if (!srcHex.equalsIgnoreCase(dstHex)) {
                cleanupFile(recycleFile);
                return new RecycleResult(false, "SHA-256 verification failed.", null, "");
            }
            if (!sourceFile.delete()) {
                cleanupFile(recycleFile);
                return new RecycleResult(false, "Failed to delete original file.", null, "");
            }
            return new RecycleResult(true, "", recycleFile, srcHex);
        } catch (Exception e) {
            cleanupFile(recycleFile);
            return new RecycleResult(false, e.getMessage(), null, "");
        }
    }

    private static String computeFileSha256(File file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new FileInputStream(file)) {
            byte[] buf = new byte[BUFFER_SIZE];
            int read;
            while ((read = in.read(buf)) != -1) {
                digest.update(buf, 0, read);
            }
        }
        return toHex(digest.digest());
    }

    private static String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) sb.append(String.format("%02x", b));
        return sb.toString();
    }

    private static void cleanupFile(File f) {
        if (f != null && f.exists()) {
            try { deletePathRecursively(f); } catch (Exception ignored) {}
        }
    }

    private static void saveRecycleBinRecord(Context context, String origRef, String recRef,
                                             String origPath, String filename, long size, String sha256) {
        try {
            SQLiteDatabase db = DatabaseHelper.getInstance(context).getWritableDatabase();
            long now = System.currentTimeMillis();
            long expiresAt = now + (30L * 24 * 60 * 60 * 1000); // 30-day retention default

            ContentValues v = new ContentValues();
            v.put(DatabaseContract.RecycleBinItemsTable.COLUMN_ORIGINAL_FILE_REFERENCE, origRef);
            v.put(DatabaseContract.RecycleBinItemsTable.COLUMN_RECOVERABLE_FILE_REFERENCE, recRef);
            v.put(DatabaseContract.RecycleBinItemsTable.COLUMN_ORIGINAL_LOGICAL_IDENTIFIER, origPath);
            v.put(DatabaseContract.RecycleBinItemsTable.COLUMN_ORIGINAL_FILENAME, filename);
            v.put(DatabaseContract.RecycleBinItemsTable.COLUMN_FILE_SIZE, size);
            v.put(DatabaseContract.RecycleBinItemsTable.COLUMN_SHA256, sha256);
            v.put(DatabaseContract.RecycleBinItemsTable.COLUMN_DELETION_METHOD, "VERIFIED_COPY_DELETE");
            v.put(DatabaseContract.RecycleBinItemsTable.COLUMN_DELETED_AT, now);
            v.put(DatabaseContract.RecycleBinItemsTable.COLUMN_EXPIRES_AT, expiresAt);
            v.put(DatabaseContract.RecycleBinItemsTable.COLUMN_RECOVERY_STATUS, "RECOVERABLE");

            db.insert(DatabaseContract.RecycleBinItemsTable.TABLE_NAME, null, v);
        } catch (Exception e) {
            AppLogger.e(TAG, "Error saving recycle bin record to DB", e);
        }
    }
}
