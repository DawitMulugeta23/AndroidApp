package com.fileguard.app.services;

import com.fileguard.app.models.FileCategory;
import com.fileguard.app.models.FileItem;

import java.util.Locale;

/**
 * Rule-based file categorization service using MIME type, file extension,
 * and filename heuristics (e.g. screenshot detection).
 */
public class FileCategorizerService {

    public static FileCategory categorize(FileItem fileItem) {
        if (fileItem == null || fileItem.isDirectory()) {
            return FileCategory.OTHER_FILES;
        }

        String mime = fileItem.getMimeType() != null ? fileItem.getMimeType().toLowerCase(Locale.getDefault()) : "";
        String ext = fileItem.getExtension().toLowerCase(Locale.getDefault());
        String name = fileItem.getName() != null ? fileItem.getName().toLowerCase(Locale.getDefault()) : "";

        // 1. PDFs
        if (mime.contains("pdf") || ext.equals("pdf")) {
            return FileCategory.PDFS;
        }

        // 2. Word Documents
        if (mime.contains("word") || mime.contains("officedocument.wordprocessingml") || ext.equals("doc") || ext.equals("docx")) {
            return FileCategory.WORD_DOCS;
        }

        // 3. Spreadsheets
        if (mime.contains("excel") || mime.contains("spreadsheet") || ext.equals("xls") || ext.equals("xlsx") || ext.equals("csv")) {
            return FileCategory.SPREADSHEETS;
        }

        // 4. Presentations
        if (mime.contains("powerpoint") || mime.contains("presentation") || ext.equals("ppt") || ext.equals("pptx")) {
            return FileCategory.PRESENTATIONS;
        }

        // 5. Screenshots
        if (mime.startsWith("image/") && (name.contains("screenshot") || name.contains("screen_shot") || name.contains("scrn"))) {
            return FileCategory.SCREENSHOTS;
        }

        // 6. Photos
        if (mime.startsWith("image/") && (name.startsWith("img_") || name.startsWith("dcim") || ext.equals("jpg") || ext.equals("jpeg") || ext.equals("heic") || ext.equals("dng"))) {
            return FileCategory.PHOTOS;
        }

        // 7. Generic Images
        if (mime.startsWith("image/") || ext.equals("png") || ext.equals("webp") || ext.equals("gif") || ext.equals("svg")) {
            return FileCategory.IMAGES;
        }

        // 8. Videos
        if (mime.startsWith("video/") || ext.equals("mp4") || ext.equals("mkv") || ext.equals("mov") || ext.equals("avi") || ext.equals("webm")) {
            return FileCategory.VIDEOS;
        }

        // 9. Audio
        if (mime.startsWith("audio/") || ext.equals("mp3") || ext.equals("wav") || ext.equals("flac") || ext.equals("m4a") || ext.equals("aac")) {
            return FileCategory.AUDIO;
        }

        // 10. Archives
        if (mime.contains("zip") || mime.contains("compressed") || mime.contains("tar") || ext.equals("zip") || ext.equals("rar") || ext.equals("7z") || ext.equals("tar") || ext.equals("gz")) {
            return FileCategory.ARCHIVES;
        }

        // 11. Applications / Packages
        if (mime.contains("android.package-archive") || ext.equals("apk") || ext.equals("xapk") || ext.equals("apks")) {
            return FileCategory.APPLICATIONS;
        }

        // 12. General Documents
        if (mime.startsWith("text/") || ext.equals("txt") || ext.equals("rtf") || ext.equals("md") || ext.equals("json") || ext.equals("xml")) {
            return FileCategory.DOCUMENTS;
        }

        // 13. Fallback to Other Files
        return FileCategory.OTHER_FILES;
    }
}
