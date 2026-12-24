package com.fileguard.app.services;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.webkit.MimeTypeMap;

import androidx.documentfile.provider.DocumentFile;

import com.fileguard.app.models.FileItem;
import com.fileguard.app.models.FileMetadata;
import com.fileguard.app.storage.StorageStatsHelper;
import com.fileguard.app.utils.AppLogger;

import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Core Service layer executing secure file I/O operations (Open, Copy, Move, Rename, Delete, Create Folder, Metadata Inspection).
 */
public class FileOperationService {

    private static final String TAG = "FileOperationService";
    private static final int BUFFER_SIZE = 64 * 1024; // 64 KB streaming buffer

    public static boolean openFile(Context context, FileItem fileItem) {
        if (context == null || fileItem == null || fileItem.getUri() == null) return false;
        try {
            Uri uri = fileItem.getUri();
            if ("file".equalsIgnoreCase(uri.getScheme()) && uri.getPath() != null) {
                File file = new File(uri.getPath());
                if (!file.exists()) return false;
                uri = androidx.core.content.FileProvider.getUriForFile(
                        context,
                        context.getPackageName() + ".fileprovider",
                        file
                );
            }

            Intent intent = new Intent(Intent.ACTION_VIEW);
            String mimeType = fileItem.getMimeType();
            if (mimeType == null || mimeType.isEmpty() || "*/*".equals(mimeType) || "application/octet-stream".equals(mimeType)) {
                String inferred = getMimeTypeFromExtension(fileItem.getExtension());
                if (!inferred.isEmpty()) {
                    mimeType = inferred;
                } else if (mimeType == null || mimeType.isEmpty()) {
                    mimeType = "*/*";
                }
            }

            intent.setDataAndType(uri, mimeType);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);

            context.startActivity(Intent.createChooser(intent, "Open file with"));
            return true;
        } catch (Exception e) {
            AppLogger.e(TAG, "Failed to open file: " + fileItem.getName(), e);
            return false;
        }
    }

    public static boolean copyFile(Context context, Uri sourceUri, Uri destFolderUri, String fileName) {
        if (context == null || sourceUri == null || destFolderUri == null) return false;
        try {
            DocumentFile destDir = DocumentFile.fromTreeUri(context, destFolderUri);
            if (destDir == null || !destDir.canWrite()) return false;

            String mimeType = context.getContentResolver().getType(sourceUri);
            if (mimeType == null) mimeType = "application/octet-stream";

            DocumentFile newFile = destDir.createFile(mimeType, fileName != null ? fileName : "copied_file");
            if (newFile == null) return false;

            try (InputStream in = context.getContentResolver().openInputStream(sourceUri);
                 OutputStream out = context.getContentResolver().openOutputStream(newFile.getUri())) {

                if (in == null || out == null) return false;

                byte[] buffer = new byte[BUFFER_SIZE];
                int bytesRead;
                while ((bytesRead = in.read(buffer)) != -1) {
                    out.write(buffer, 0, bytesRead);
                }
                out.flush();
            }

            AppLogger.i(TAG, "File copied successfully to: " + newFile.getUri());
            return true;
        } catch (Exception e) {
            AppLogger.e(TAG, "Error copying file from " + sourceUri, e);
            return false;
        }
    }

    public static boolean moveFile(Context context, Uri sourceUri, Uri destFolderUri, String fileName) {
        if (context == null || sourceUri == null || destFolderUri == null) return false;
        try {
            // Copy file first
            boolean copySuccess = copyFile(context, sourceUri, destFolderUri, fileName);
            if (!copySuccess) {
                AppLogger.e(TAG, "Move operation aborted: Copy step failed.");
                return false;
            }

            // Verify and delete original safely
            return deleteFile(context, sourceUri);
        } catch (Exception e) {
            AppLogger.e(TAG, "Error moving file", e);
            return false;
        }
    }

    public static boolean renameFile(Context context, Uri targetUri, String newName) {
        if (context == null || targetUri == null || newName == null || newName.trim().isEmpty()) return false;
        String cleanName = newName.trim();
        try {
            if ("file".equalsIgnoreCase(targetUri.getScheme()) && targetUri.getPath() != null) {
                File source = new File(targetUri.getPath());
                File parent = source.getParentFile();
                if (!source.exists() || parent == null) return false;
                File dest = new File(parent, cleanName);
                if (dest.exists()) return false;
                return source.renameTo(dest);
            }
            DocumentFile documentFile = DocumentFile.fromSingleUri(context, targetUri);
            if (documentFile != null && documentFile.exists()) {
                return documentFile.renameTo(cleanName);
            }
        } catch (Exception e) {
            AppLogger.e(TAG, "Error renaming file", e);
        }
        return false;
    }

    public static boolean deleteFile(Context context, Uri targetUri) {
        if (context == null || targetUri == null) return false;
        try {
            if ("file".equalsIgnoreCase(targetUri.getScheme()) && targetUri.getPath() != null) {
                File target = new File(targetUri.getPath());
                return deleteFileRecursively(target);
            }
            DocumentFile documentFile = DocumentFile.fromSingleUri(context, targetUri);
            if (documentFile != null && documentFile.exists()) {
                return documentFile.delete();
            } else {
                return context.getContentResolver().delete(targetUri, null, null) > 0;
            }
        } catch (Exception e) {
            AppLogger.e(TAG, "Error deleting file: " + targetUri, e);
            return false;
        }
    }

    private static boolean deleteFileRecursively(File target) {
        if (target == null || !target.exists()) return false;
        if (target.isDirectory()) {
            File[] children = target.listFiles();
            if (children != null) {
                for (File child : children) {
                    if (!deleteFileRecursively(child)) {
                        return false;
                    }
                }
            }
        }
        return target.delete();
    }

    public static Uri createFolder(Context context, Uri parentDirUri, String folderName) {
        if (context == null || parentDirUri == null || folderName == null || folderName.trim().isEmpty()) return null;
        String cleanName = folderName.trim();
        try {
            if ("file".equalsIgnoreCase(parentDirUri.getScheme()) && parentDirUri.getPath() != null) {
                File parent = new File(parentDirUri.getPath());
                if (!parent.exists() || !parent.isDirectory()) return null;
                File newDir = new File(parent, cleanName);
                if (newDir.exists()) return null;
                return newDir.mkdir() ? Uri.fromFile(newDir) : null;
            }
            if (DocumentsContract.isDocumentUri(context, parentDirUri)) {
                return DocumentsContract.createDocument(
                        context.getContentResolver(),
                        parentDirUri,
                        DocumentsContract.Document.MIME_TYPE_DIR,
                        cleanName
                );
            }
            DocumentFile parentDir = DocumentFile.fromTreeUri(context, parentDirUri);
            if (parentDir != null && parentDir.canWrite()) {
                DocumentFile newDir = parentDir.createDirectory(cleanName);
                if (newDir != null) return newDir.getUri();
            }
        } catch (Exception e) {
            AppLogger.e(TAG, "Error creating folder: " + folderName, e);
        }
        return null;
    }

    public static boolean copyRecursive(Context context, Uri sourceUri, Uri destFolderUri, String targetName) {
        if (context == null || sourceUri == null || destFolderUri == null) return false;
        try {
            DocumentFile sourceDoc = DocumentFile.fromSingleUri(context, sourceUri);
            if (sourceDoc == null || !sourceDoc.exists()) {
                sourceDoc = DocumentFile.fromTreeUri(context, sourceUri);
            }
            if (sourceDoc == null || !sourceDoc.exists()) return false;

            DocumentFile destDir = DocumentFile.fromTreeUri(context, destFolderUri);
            if (destDir == null || !destDir.canWrite()) return false;

            String name = targetName != null && !targetName.isEmpty() ? targetName : (sourceDoc.getName() != null ? sourceDoc.getName() : "folder");

            if (!sourceDoc.isDirectory()) {
                return copyFile(context, sourceUri, destFolderUri, name);
            }

            DocumentFile newDir = destDir.createDirectory(name);
            if (newDir == null) return false;

            DocumentFile[] children = sourceDoc.listFiles();
            if (children != null) {
                for (DocumentFile child : children) {
                    if (child == null) continue;
                    if (child.isDirectory()) {
                        copyRecursive(context, child.getUri(), newDir.getUri(), child.getName());
                    } else {
                        copyFile(context, child.getUri(), newDir.getUri(), child.getName());
                    }
                }
            }
            return true;
        } catch (Exception e) {
            AppLogger.e(TAG, "Error in recursive copy", e);
            return false;
        }
    }

    public static boolean moveRecursive(Context context, Uri sourceUri, Uri destFolderUri, String targetName) {
        boolean copied = copyRecursive(context, sourceUri, destFolderUri, targetName);
        if (copied) {
            return deleteFile(context, sourceUri);
        }
        return false;
    }

    public static boolean deleteToRecycleBin(Context context, FileItem item) {
        if (context == null || item == null || item.getUri() == null) return false;
        return com.fileguard.app.recyclebin.RecycleBinService.moveToRecycleBin(
                context, item.getUri(), item.getName(), item.getSize()
        );
    }

    public static FileMetadata inspectMetadata(Context context, FileItem item) {
        if (context == null || item == null) return null;

        String name = item.getName();
        String ext = item.getExtension();
        String mime = item.getMimeType();
        Uri uri = item.getUri();
        long size = item.getSize();
        long modified = item.getLastModified();

        boolean canRead = true;
        boolean canWrite = false;
        int imgWidth = 0;
        int imgHeight = 0;

        try {
            DocumentFile doc = DocumentFile.fromSingleUri(context, uri);
            if (doc != null) {
                canRead = doc.canRead();
                canWrite = doc.canWrite();
            }
        } catch (Exception ignored) {
        }

        // Image dimensions resolution if media type is image
        if (mime != null && mime.startsWith("image/")) {
            try (InputStream is = context.getContentResolver().openInputStream(uri)) {
                if (is != null) {
                    BitmapFactory.Options options = new BitmapFactory.Options();
                    options.inJustDecodeBounds = true;
                    BitmapFactory.decodeStream(is, null, options);
                    imgWidth = options.outWidth;
                    imgHeight = options.outHeight;
                }
            } catch (Exception ignored) {
            }
        }

        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault());
        String formattedDate = modified > 0 ? sdf.format(new Date(modified < 10000000000L ? modified * 1000L : modified)) : "Unknown";

        return new FileMetadata(
                name,
                ext,
                mime != null ? mime : "application/octet-stream",
                uri,
                uri.toString(),
                size,
                StorageStatsHelper.formatBytes(size),
                modified,
                formattedDate,
                canRead,
                canWrite,
                imgWidth,
                imgHeight,
                uri.getAuthority() != null ? uri.getAuthority() : "Local ContentProvider"
        );
    }

    public static String getMimeTypeFromExtension(String extension) {
        if (extension == null || extension.isEmpty()) return "*/*";
        String type = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension.toLowerCase(Locale.getDefault()));
        return type != null ? type : "*/*";
    }
}
