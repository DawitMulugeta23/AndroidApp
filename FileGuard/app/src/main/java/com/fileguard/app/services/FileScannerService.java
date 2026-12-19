package com.fileguard.app.services;

import android.content.Context;
import com.fileguard.app.models.FileItem;
import java.util.ArrayList;
import java.util.List;

/**
 * Service layer abstraction for future storage scanning operations.
 */
public class FileScannerService {

    private final Context context;

    public FileScannerService(Context context) {
        this.context = context.getApplicationContext();
    }

    public List<FileItem> scanDirectory(String path) {
        // Foundation stub for scanning directory contents
        return new ArrayList<>();
    }
}
