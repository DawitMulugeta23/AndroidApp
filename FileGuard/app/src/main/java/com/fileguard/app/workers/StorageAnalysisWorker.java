package com.fileguard.app.workers;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.fileguard.app.services.StorageAnalyzerService;
import com.fileguard.app.utils.AppLogger;

/**
 * WorkManager Worker performing deferred background storage analysis and historical snapshot recording.
 */
public class StorageAnalysisWorker extends Worker {

    private static final String TAG = "StorageAnalysisWorker";

    public StorageAnalysisWorker(@NonNull Context context, @NonNull WorkerParameters workerParams) {
        super(context, workerParams);
    }

    @NonNull
    @Override
    public Result doWork() {
        AppLogger.i(TAG, "Executing background StorageAnalysisWorker...");
        try {
            StorageAnalyzerService analyzerService = new StorageAnalyzerService(getApplicationContext());
            analyzerService.performFullStorageAnalysis(100 * 1024 * 1024L);
            return Result.success();
        } catch (Exception e) {
            AppLogger.e(TAG, "StorageAnalysisWorker failed", e);
            return Result.failure();
        }
    }
}
