package com.fileguard.app.services;

import android.content.Context;
import android.net.Uri;

import com.fileguard.app.models.FileItem;
import com.fileguard.app.models.SignatureMatchStatus;
import com.fileguard.app.utils.AppLogger;

import java.io.InputStream;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Binary magic bytes file signature detector and extension mismatch analyzer.
 * Inspects header bytes of Android files to verify true file format vs extension spoofing.
 */
public class FileSignatureDetector {

    private static final String TAG = "FileSignatureDetector";
    private static final int MAX_HEADER_BYTES = 64;

    public static class FileTypeDetectionResult {
        private final Uri fileUri;
        private final String declaredExtension;
        private final String declaredMimeType;
        private final String detectedFormat;
        private final SignatureMatchStatus matchStatus;
        private final String signatureHex;
        private final String mismatchDetails;

        public FileTypeDetectionResult(Uri fileUri, String declaredExtension, String declaredMimeType,
                                        String detectedFormat, SignatureMatchStatus matchStatus,
                                        String signatureHex, String mismatchDetails) {
            this.fileUri = fileUri;
            this.declaredExtension = declaredExtension != null ? declaredExtension.toLowerCase(Locale.getDefault()) : "";
            this.declaredMimeType = declaredMimeType != null ? declaredMimeType : "";
            this.detectedFormat = detectedFormat != null ? detectedFormat : "Unknown";
            this.matchStatus = matchStatus != null ? matchStatus : SignatureMatchStatus.UNKNOWN_SIGNATURE;
            this.signatureHex = signatureHex != null ? signatureHex : "";
            this.mismatchDetails = mismatchDetails != null ? mismatchDetails : "";
        }

        public Uri getFileUri() {
            return fileUri;
        }

        public String getDeclaredExtension() {
            return declaredExtension;
        }

        public String getDeclaredMimeType() {
            return declaredMimeType;
        }

        public String getDetectedFormat() {
            return detectedFormat;
        }

        public SignatureMatchStatus getMatchStatus() {
            return matchStatus;
        }

        public String getSignatureHex() {
            return signatureHex;
        }

        public String getMismatchDetails() {
            return mismatchDetails;
        }
    }

    public static FileTypeDetectionResult detectFileType(Context context, FileItem item) {
        if (context == null || item == null || item.getUri() == null) {
            return new FileTypeDetectionResult(null, "", "", "Unreadable", SignatureMatchStatus.UNREADABLE, "", "Invalid input parameters");
        }

        String ext = item.getExtension();
        String mime = item.getMimeType();

        try (InputStream in = context.getContentResolver().openInputStream(item.getUri())) {
            if (in == null) {
                return new FileTypeDetectionResult(item.getUri(), ext, mime, "Unreadable", SignatureMatchStatus.UNREADABLE, "", "Cannot open file stream");
            }

            byte[] header = new byte[MAX_HEADER_BYTES];
            int read = in.read(header);
            if (read < 4) {
                return new FileTypeDetectionResult(item.getUri(), ext, mime, "Insufficient Data", SignatureMatchStatus.INSUFFICIENT_DATA, "", "File too small (<4 bytes)");
            }

            String sigHex = bytesToHex(header, Math.min(read, 16));
            String detectedFormat = identifyFormat(header, read);
            SignatureMatchStatus status = evaluateMatch(ext, mime, detectedFormat);

            String details = "";
            if (status == SignatureMatchStatus.EXTENSION_MISMATCH) {
                details = "CRITICAL WARNING: Declared extension '." + ext + "' conflicts with binary header signature (" + detectedFormat + ")!";
            } else if (status == SignatureMatchStatus.MATCH) {
                details = "Binary header matches declared extension (." + ext + ")";
            }

            AppLogger.d(TAG, "Signature detection for " + item.getName() + ": Format=" + detectedFormat + ", Status=" + status);
            return new FileTypeDetectionResult(item.getUri(), ext, mime, detectedFormat, status, sigHex, details);

        } catch (Exception e) {
            AppLogger.e(TAG, "Error detecting file signature for " + item.getUri(), e);
            return new FileTypeDetectionResult(item.getUri(), ext, mime, "Unreadable", SignatureMatchStatus.UNREADABLE, "", e.getMessage());
        }
    }

    private static String identifyFormat(byte[] header, int length) {
        if (length < 4) return "Unknown";

        // 1. PNG: 89 50 4E 47 0D 0A 1A 0A
        if (matchBytes(header, 0, (byte) 0x89, (byte) 0x50, (byte) 0x4E, (byte) 0x47)) {
            return "PNG Image";
        }
        // 2. JPEG: FF D8 FF
        if (matchBytes(header, 0, (byte) 0xFF, (byte) 0xD8, (byte) 0xFF)) {
            return "JPEG Image";
        }
        // 3. GIF: 47 49 46 38 ("GIF8")
        if (matchBytes(header, 0, (byte) 'G', (byte) 'I', (byte) 'F', (byte) '8')) {
            return "GIF Image";
        }
        // 4. PDF: 25 50 44 46 ("%PDF")
        if (matchBytes(header, 0, (byte) '%', (byte) 'P', (byte) 'D', (byte) 'F')) {
            return "PDF Document";
        }
        // 5. ZIP / APK / JAR / DOCX: 50 4B 03 04 ("PK..")
        if (matchBytes(header, 0, (byte) 'P', (byte) 'K', (byte) 0x03, (byte) 0x04)) {
            return "ZIP Archive / OpenXML Package";
        }
        // 6. GZIP: 1F 8B
        if (matchBytes(header, 0, (byte) 0x1F, (byte) 0x8B)) {
            return "GZIP Compressed Archive";
        }
        // 7. RAR: 52 61 72 21 ("Rar!")
        if (matchBytes(header, 0, (byte) 'R', (byte) 'a', (byte) 'r', (byte) '!')) {
            return "RAR Archive";
        }
        // 8. 7-Zip: 37 7A BC AF
        if (matchBytes(header, 0, (byte) 0x37, (byte) 0x7A, (byte) 0xBC, (byte) 0xAF)) {
            return "7-Zip Archive";
        }
        // 9. ELF Executable: 7F 45 4C 46 ("\x7fELF")
        if (matchBytes(header, 0, (byte) 0x7F, (byte) 'E', (byte) 'L', (byte) 'F')) {
            return "ELF Executable Binary";
        }
        // 10. SQLite Database: 53 51 4C 69 ("SQLi")
        if (matchBytes(header, 0, (byte) 'S', (byte) 'Q', (byte) 'L', (byte) 'i')) {
            return "SQLite Database";
        }
        // 11. RIFF Container (WebP or WAV)
        if (matchBytes(header, 0, (byte) 'R', (byte) 'I', (byte) 'F', (byte) 'F') && length >= 12) {
            if (matchBytes(header, 8, (byte) 'W', (byte) 'E', (byte) 'B', (byte) 'P')) {
                return "WebP Image";
            }
            if (matchBytes(header, 8, (byte) 'W', (byte) 'A', (byte) 'V', (byte) 'E')) {
                return "WAV Audio";
            }
            return "RIFF Container";
        }
        // 12. MP3: 49 44 33 ("ID3")
        if (matchBytes(header, 0, (byte) 'I', (byte) 'D', (byte) '3')) {
            return "MP3 Audio (ID3)";
        }
        // 13. MP4 / M4A: ftyp at offset 4
        if (length >= 8 && matchBytes(header, 4, (byte) 'f', (byte) 't', (byte) 'y', (byte) 'p')) {
            return "MP4 / ISO Media Container";
        }

        return "Unknown Format";
    }

    private static boolean matchBytes(byte[] header, int offset, byte... pattern) {
        if (header == null || header.length < offset + pattern.length) return false;
        for (int i = 0; i < pattern.length; i++) {
            if (header[offset + i] != pattern[i]) return false;
        }
        return true;
    }

    private static SignatureMatchStatus evaluateMatch(String ext, String mime, String detectedFormat) {
        if ("Unknown Format".equals(detectedFormat)) {
            return SignatureMatchStatus.UNKNOWN_SIGNATURE;
        }

        ext = ext != null ? ext.toLowerCase(Locale.getDefault()) : "";
        mime = mime != null ? mime.toLowerCase(Locale.getDefault()) : "";

        // Check format vs extension alignment
        if (detectedFormat.contains("PNG") && (ext.equals("png") || mime.contains("png"))) return SignatureMatchStatus.MATCH;
        if (detectedFormat.contains("JPEG") && (ext.equals("jpg") || ext.equals("jpeg") || mime.contains("jpeg"))) return SignatureMatchStatus.MATCH;
        if (detectedFormat.contains("GIF") && (ext.equals("gif") || mime.contains("gif"))) return SignatureMatchStatus.MATCH;
        if (detectedFormat.contains("PDF") && (ext.equals("pdf") || mime.contains("pdf"))) return SignatureMatchStatus.MATCH;
        if (detectedFormat.contains("ZIP") && (ext.equals("zip") || ext.equals("apk") || ext.equals("jar") || ext.equals("docx") || ext.equals("xlsx") || mime.contains("zip"))) return SignatureMatchStatus.MATCH;
        if (detectedFormat.contains("GZIP") && (ext.equals("gz") || ext.equals("gzip"))) return SignatureMatchStatus.MATCH;
        if (detectedFormat.contains("RAR") && ext.equals("rar")) return SignatureMatchStatus.MATCH;
        if (detectedFormat.contains("7-Zip") && ext.equals("7z")) return SignatureMatchStatus.MATCH;
        if (detectedFormat.contains("SQLite") && (ext.equals("db") || ext.equals("sqlite"))) return SignatureMatchStatus.MATCH;
        if (detectedFormat.contains("WebP") && (ext.equals("webp") || mime.contains("webp"))) return SignatureMatchStatus.MATCH;
        if (detectedFormat.contains("WAV") && (ext.equals("wav") || mime.contains("wav"))) return SignatureMatchStatus.MATCH;
        if (detectedFormat.contains("MP3") && (ext.equals("mp3") || mime.contains("mp3"))) return SignatureMatchStatus.MATCH;
        if (detectedFormat.contains("MP4") && (ext.equals("mp4") || ext.equals("m4a") || mime.contains("mp4"))) return SignatureMatchStatus.MATCH;

        // Executable disguised as image or document!
        if (detectedFormat.contains("ELF") || detectedFormat.contains("ZIP")) {
            if (ext.equals("jpg") || ext.equals("png") || ext.equals("pdf") || ext.equals("txt")) {
                return SignatureMatchStatus.EXTENSION_MISMATCH;
            }
        }

        return SignatureMatchStatus.EXTENSION_MISMATCH;
    }

    private static String bytesToHex(byte[] bytes, int length) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < length; i++) {
            sb.append(String.format("%02X ", bytes[i]));
        }
        return sb.toString().trim();
    }
}
