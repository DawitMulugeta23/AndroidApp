package com.fileguard.app.models;

/**
 * Rule-based file classification categories.
 */
public enum FileCategory {
    DOCUMENTS("Documents"),
    PDFS("PDFs"),
    WORD_DOCS("Word Documents"),
    SPREADSHEETS("Spreadsheets"),
    PRESENTATIONS("Presentations"),
    IMAGES("Images"),
    PHOTOS("Photos"),
    SCREENSHOTS("Screenshots"),
    VIDEOS("Videos"),
    AUDIO("Audio"),
    ARCHIVES("Archives"),
    APPLICATIONS("Applications"),
    OTHER_FILES("Other Files");

    private final String displayName;

    FileCategory(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
