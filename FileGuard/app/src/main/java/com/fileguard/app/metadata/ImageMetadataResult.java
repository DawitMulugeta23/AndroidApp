package com.fileguard.app.metadata;

import android.net.Uri;

/**
 * Value object holding extracted image EXIF metadata fields and privacy risk assessment.
 */
public class ImageMetadataResult {

    private final Uri fileUri;
    private final String imageFormat;
    private final int width;
    private final int height;
    private final boolean hasGps;
    private final double gpsLatitude;
    private final double gpsLongitude;
    private final double gpsAltitude;
    private final boolean hasCameraMetadata;
    private final String cameraMake;
    private final String cameraModel;
    private final String software;
    private final boolean hasCaptureTimestamp;
    private final String dateTimeOriginal;
    private final String exposureTime;
    private final String aperture;
    private final String iso;
    private final String focalLength;
    private final int orientation;
    private final String privacyRiskLevel; // "HIGH", "MEDIUM", "LOW"

    public ImageMetadataResult(Uri fileUri, String imageFormat, int width, int height,
                               boolean hasGps, double gpsLatitude, double gpsLongitude, double gpsAltitude,
                               boolean hasCameraMetadata, String cameraMake, String cameraModel, String software,
                               boolean hasCaptureTimestamp, String dateTimeOriginal, String exposureTime,
                               String aperture, String iso, String focalLength, int orientation) {
        this.fileUri = fileUri;
        this.imageFormat = imageFormat != null ? imageFormat : "JPEG";
        this.width = width;
        this.height = height;
        this.hasGps = hasGps;
        this.gpsLatitude = gpsLatitude;
        this.gpsLongitude = gpsLongitude;
        this.gpsAltitude = gpsAltitude;
        this.hasCameraMetadata = hasCameraMetadata;
        this.cameraMake = cameraMake != null ? cameraMake : "";
        this.cameraModel = cameraModel != null ? cameraModel : "";
        this.software = software != null ? software : "";
        this.hasCaptureTimestamp = hasCaptureTimestamp;
        this.dateTimeOriginal = dateTimeOriginal != null ? dateTimeOriginal : "";
        this.exposureTime = exposureTime != null ? exposureTime : "";
        this.aperture = aperture != null ? aperture : "";
        this.iso = iso != null ? iso : "";
        this.focalLength = focalLength != null ? focalLength : "";
        this.orientation = orientation;

        if (hasGps) {
            this.privacyRiskLevel = "HIGH";
        } else if (hasCameraMetadata || hasCaptureTimestamp) {
            this.privacyRiskLevel = "MEDIUM";
        } else {
            this.privacyRiskLevel = "LOW";
        }
    }

    public Uri getFileUri() {
        return fileUri;
    }

    public String getImageFormat() {
        return imageFormat;
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    public boolean hasGps() {
        return hasGps;
    }

    public double getGpsLatitude() {
        return gpsLatitude;
    }

    public double getGpsLongitude() {
        return gpsLongitude;
    }

    public double getGpsAltitude() {
        return gpsAltitude;
    }

    public boolean hasCameraMetadata() {
        return hasCameraMetadata;
    }

    public String getCameraMake() {
        return cameraMake;
    }

    public String getCameraModel() {
        return cameraModel;
    }

    public String getSoftware() {
        return software;
    }

    public boolean hasCaptureTimestamp() {
        return hasCaptureTimestamp;
    }

    public String getDateTimeOriginal() {
        return dateTimeOriginal;
    }

    public String getExposureTime() {
        return exposureTime;
    }

    public String getAperture() {
        return aperture;
    }

    public String getIso() {
        return iso;
    }

    public String getFocalLength() {
        return focalLength;
    }

    public int getOrientation() {
        return orientation;
    }

    public String getPrivacyRiskLevel() {
        return privacyRiskLevel;
    }
}
