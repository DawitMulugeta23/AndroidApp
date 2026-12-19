package com.fileguard.app.metadata;

import android.content.Context;
import android.media.ExifInterface;
import android.net.Uri;

import com.fileguard.app.utils.AppLogger;

import java.io.InputStream;

/**
 * Image metadata inspector extracting EXIF tags, GPS coordinates, camera information,
 * and capture timestamps without modifying original files.
 */
public class ImageMetadataInspector {

    private static final String TAG = "ImageMetadataInspector";

    public static ImageMetadataResult inspectImage(Context context, Uri imageUri) {
        if (context == null || imageUri == null) return null;

        try (InputStream in = context.getContentResolver().openInputStream(imageUri)) {
            if (in == null) return null;

            ExifInterface exif = new ExifInterface(in);

            // 1. Location / GPS Metadata
            float[] latLong = new float[2];
            boolean hasGps = exif.getLatLong(latLong);
            double lat = hasGps ? latLong[0] : 0.0;
            double lon = hasGps ? latLong[1] : 0.0;
            double alt = exif.getAltitude(0.0);

            // 2. Camera Metadata
            String make = exif.getAttribute(ExifInterface.TAG_MAKE);
            String model = exif.getAttribute(ExifInterface.TAG_MODEL);
            String software = exif.getAttribute(ExifInterface.TAG_SOFTWARE);
            boolean hasCamera = (make != null && !make.isEmpty()) || (model != null && !model.isEmpty());

            // 3. Capture Info
            String dateOriginal = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL);
            if (dateOriginal == null) dateOriginal = exif.getAttribute(ExifInterface.TAG_DATETIME);
            boolean hasDate = dateOriginal != null && !dateOriginal.isEmpty();

            String exposure = exif.getAttribute(ExifInterface.TAG_EXPOSURE_TIME);
            String aperture = exif.getAttribute(ExifInterface.TAG_F_NUMBER);
            String iso = exif.getAttribute(ExifInterface.TAG_ISO_SPEED_RATINGS);
            String focal = exif.getAttribute(ExifInterface.TAG_FOCAL_LENGTH);

            // 4. Dimensions & Orientation
            int width = exif.getAttributeInt(ExifInterface.TAG_IMAGE_WIDTH, 0);
            int height = exif.getAttributeInt(ExifInterface.TAG_IMAGE_LENGTH, 0);
            int orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);

            AppLogger.d(TAG, "Inspected image metadata for " + imageUri.getLastPathSegment() + ": GPS=" + hasGps + ", Camera=" + hasCamera);

            return new ImageMetadataResult(
                    imageUri,
                    "JPEG",
                    width,
                    height,
                    hasGps,
                    lat,
                    lon,
                    alt,
                    hasCamera,
                    make,
                    model,
                    software,
                    hasDate,
                    dateOriginal,
                    exposure,
                    aperture,
                    iso,
                    focal,
                    orientation
            );

        } catch (Exception e) {
            AppLogger.e(TAG, "Failed inspecting EXIF metadata: " + imageUri, e);
            return new ImageMetadataResult(imageUri, "Unknown", 0, 0, false, 0, 0, 0, false, "", "", "", false, "", "", "", "", "", 0);
        }
    }
}
