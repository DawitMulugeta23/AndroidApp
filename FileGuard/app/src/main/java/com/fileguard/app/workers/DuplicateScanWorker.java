package com.fileguard.app.workers;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.fileguard.app.models.ScanConfiguration;
import com.fileguard.app.services.DuplicateDetectionService;
import com.fileguard.app.utils.AppLogger;

/**
 * WorkManager Worker for deferrable background duplicate scans.
 */
public class DuplicateScanWorker extends Worker {

    private static final String TAG = "DuplicateScanWorker";

    public DuplicateScanWorker(@NonNull Context context, @NonNull WorkerParameters workerParams) {
        super(context, workerParams);
    }

    @NonNull
    @Override
    public Result doWork() {
        AppLogger.i(TAG, "Starting background DuplicateScanWorker...");
        try {
            ScanConfiguration config = new ScanConfiguration();
            DuplicateDetectionService.executeScan(getApplicationContext(), config, null, null);
            return Result.success();
        } catch (Exception e) {
            AppLogger.e(TAG, "Background scan failed", e);
            return Result.failure();
        }
    }
}
