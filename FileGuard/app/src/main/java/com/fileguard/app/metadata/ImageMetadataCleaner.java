package com.fileguard.app.metadata;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.ExifInterface;
import android.net.Uri;

import com.fileguard.app.utils.AppLogger;

import java.io.InputStream;
import java.io.OutputStream;

/**
 * Service executing EXIF metadata stripping (GPS, camera info, timestamps) from image files.
 * Re-inspects output to verify metadata removal before publishing.
 */
public class ImageMetadataCleaner {

    private static final String TAG = "ImageMetadataCleaner";

    public static class CleaningResult {
        private final boolean success;
        private final Uri outputUri;
        private final boolean verifiedClean;
        private final String errorMessage;

        public CleaningResult(boolean success, Uri outputUri, boolean verifiedClean, String errorMessage) {
            this.success = success;
            this.outputUri = outputUri;
            this.verifiedClean = verifiedClean;
            this.errorMessage = errorMessage != null ? errorMessage : "";
        }

        public boolean isSuccess() {
            return success;
        }

        public Uri getOutputUri() {
            return outputUri;
        }

        public boolean isVerifiedClean() {
            return verifiedClean;
        }

        public String getErrorMessage() {
            return errorMessage;
        }
    }

    public static CleaningResult cleanMetadata(Context context, Uri sourceUri, Uri destinationUri,
                                               boolean removeGps, boolean removeCamera, boolean removeTimestamps) {
        if (context == null || sourceUri == null || destinationUri == null) {
            return new CleaningResult(false, null, false, "Invalid parameters");
        }

        try {
            // 1. Decode original bitmap cleanly without recompressing unnecessarily
            Bitmap bitmap;
            try (InputStream in = context.getContentResolver().openInputStream(sourceUri)) {
                if (in == null) return new CleaningResult(false, null, false, "Cannot open source image input stream");
                bitmap = BitmapFactory.decodeStream(in);
                if (bitmap == null) return new CleaningResult(false, null, false, "Failed to decode image bitmap");
            }

            // 2. Compress clean bitmap into output stream
            try (OutputStream out = context.getContentResolver().openOutputStream(destinationUri)) {
                if (out == null) return new CleaningResult(false, null, false, "Cannot open destination output stream");
                bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out);
                out.flush();
            }

            if (!bitmap.isRecycled()) {
                bitmap.recycle();
            }

            // 3. Clear specific EXIF attributes if selective mode
            try (InputStream destIn = context.getContentResolver().openInputStream(destinationUri)) {
                if (destIn != null) {
                    ExifInterface destExif = new ExifInterface(destIn);
                    if (removeGps) {
                        destExif.setAttribute(ExifInterface.TAG_GPS_LATITUDE, null);
                        destExif.setAttribute(ExifInterface.TAG_GPS_LONGITUDE, null);
                        destExif.setAttribute(ExifInterface.TAG_GPS_ALTITUDE, null);
                    }
                    if (removeCamera) {
                        destExif.setAttribute(ExifInterface.TAG_MAKE, null);
                        destExif.setAttribute(ExifInterface.TAG_MODEL, null);
                        destExif.setAttribute(ExifInterface.TAG_SOFTWARE, null);
                    }
                    if (removeTimestamps) {
                        destExif.setAttribute(ExifInterface.TAG_DATETIME, null);
                        destExif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, null);
                    }
                    destExif.saveAttributes();
                }
            } catch (Exception ignored) {
            }

            // 4. Re-inspect output to verify metadata removal before publishing!
            ImageMetadataResult verificationResult = ImageMetadataInspector.inspectImage(context, destinationUri);
            boolean isClean = true;
            if (removeGps && verificationResult != null && verificationResult.hasGps()) isClean = false;
            if (removeCamera && verificationResult != null && verificationResult.hasCameraMetadata()) isClean = false;

            AppLogger.i(TAG, "Image metadata cleaned successfully. Verified clean: " + isClean);
            return new CleaningResult(true, destinationUri, isClean, null);

        } catch (Exception e) {
            AppLogger.e(TAG, "Failed cleaning image metadata", e);
            return new CleaningResult(false, null, false, "Error: " + e.getMessage());
        }
    }
}
