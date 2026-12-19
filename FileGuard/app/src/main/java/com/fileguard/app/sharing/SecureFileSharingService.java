package com.fileguard.app.sharing;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import androidx.core.content.FileProvider;

import com.fileguard.app.metadata.ImageMetadataCleaner;
import com.fileguard.app.security.fileencryption.EncryptionResult;
import com.fileguard.app.security.fileencryption.FileEncryptionManager;
import com.fileguard.app.utils.AppLogger;

import java.io.File;

/**
 * Service orchestrating secure local Android file sharing using FileProvider,
 * Content URIs, password-encrypted file sharing, and metadata-cleaned image sharing.
 */
public class SecureFileSharingService {

    private static final String TAG = "SecureFileSharingService";
    private static final String AUTHORITY = "com.fileguard.app.fileprovider";

    public static boolean shareFileStandard(Context context, Uri contentUri, String mimeType, String title) {
        if (context == null || contentUri == null) return false;

        try {
            Uri shareableUri = contentUri;
            if ("file".equalsIgnoreCase(contentUri.getScheme()) && contentUri.getPath() != null) {
                File file = new File(contentUri.getPath());
                shareableUri = FileProvider.getUriForFile(context, AUTHORITY, file);
            }

            Intent shareIntent = new Intent(Intent.ACTION_SEND);
            shareIntent.setType(mimeType != null && !mimeType.isEmpty() ? mimeType : "*/*");
            shareIntent.putExtra(Intent.EXTRA_STREAM, shareableUri);
            shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

            Intent chooser = Intent.createChooser(shareIntent, title != null ? title : "Share file via");
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(chooser);

            AppLogger.i(TAG, "Initiated standard file sharing for URI: " + contentUri);
            return true;
        } catch (Exception e) {
            AppLogger.e(TAG, "Error initiating standard file share", e);
            return false;
        }
    }

    public static boolean shareFileEncrypted(Context context, Uri sourceUri, Uri destFolderUri,
                                            char[] sharePassword, String title) {
        if (context == null || sourceUri == null || destFolderUri == null || sharePassword == null) {
            return false;
        }

        try {
            EncryptionResult result = FileEncryptionManager.encryptFile(
                    context, sourceUri, destFolderUri, null, sharePassword, null, null
            );

            if (result.isSuccess() && result.getDestinationUri() != null) {
                return shareFileStandard(context, result.getDestinationUri(), "application/octet-stream", title != null ? title : "Share Encrypted File (.fgenc)");
            }

            return false;
        } catch (Exception e) {
            AppLogger.e(TAG, "Error sharing password-encrypted file", e);
            return false;
        }
    }

    public static boolean shareCleanedImage(Context context, Uri sourceImageUri, Uri destFolderUri, String title) {
        if (context == null || sourceImageUri == null || destFolderUri == null) return false;

        try {
            ImageMetadataCleaner.CleaningResult result = ImageMetadataCleaner.cleanMetadata(
                    context, sourceImageUri, destFolderUri, true, true, true
            );

            if (result.isSuccess() && result.getOutputUri() != null) {
                return shareFileStandard(context, result.getOutputUri(), "image/jpeg", title != null ? title : "Share Cleaned Image");
            }

            return false;
        } catch (Exception e) {
            AppLogger.e(TAG, "Error sharing cleaned image", e);
            return false;
        }
    }
}
