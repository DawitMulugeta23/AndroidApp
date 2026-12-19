package com.fileguard.app.workers;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.models.FileChangeType;
import com.fileguard.app.models.FileItem;
import com.fileguard.app.monitoring.FileChangeEvent;
import com.fileguard.app.monitoring.FileChangeRepositoryImpl;
import com.fileguard.app.storage.MediaStoreManager;
import com.fileguard.app.utils.AppLogger;

import java.util.List;

/**
 * WorkManager Worker performing periodic filesystem reconciliation to catch changes missable by ContentObservers.
 */
public class FileChangeReconciliationWorker extends Worker {

    private static final String TAG = "FileChangeReconciliationWorker";

    public FileChangeReconciliationWorker(@NonNull Context context, @NonNull WorkerParameters workerParams) {
        super(context, workerParams);
    }

    @NonNull
    @Override
    public Result doWork() {
        AppLogger.i(TAG, "Executing periodic FileChangeReconciliationWorker...");
        try {
            MediaStoreManager manager = new MediaStoreManager(getApplicationContext());
            FileChangeRepositoryImpl repository = new FileChangeRepositoryImpl(DatabaseHelper.getInstance(getApplicationContext()));

            List<FileItem> currentFiles = manager.queryAllDeviceFiles();
            long now = System.currentTimeMillis();

            for (FileItem item : currentFiles) {
                if (isStopped()) return Result.failure();
                if (item != null && item.getUri() != null) {
                    FileChangeEvent event = new FileChangeEvent(
                            0,
                            item.getUri().toString(),
                            "",
                            item.getPath(),
                            FileChangeType.FILE_CREATED,
                            0,
                            item.getSize(),
                            0,
                            item.getLastModified(),
                            "ReconciliationScan",
                            "PROCESSED",
                            now
                    );
                    repository.logChangeEvent(event);
                }
            }

            AppLogger.i(TAG, "Reconciliation scan completed for " + currentFiles.size() + " files.");
            return Result.success();

        } catch (Exception e) {
            AppLogger.e(TAG, "FileChangeReconciliationWorker failed", e);
            return Result.failure();
        }
    }
}
