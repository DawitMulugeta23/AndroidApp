package com.fileguard.app.workers;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.fileguard.app.utils.AppLogger;

/**
 * Base WorkManager Worker for background file operations and background scanning tasks.
 */
public class FileWorker extends Worker {

    private static final String TAG = "FileWorker";

    public FileWorker(@NonNull Context context, @NonNull WorkerParameters workerParams) {
        super(context, workerParams);
    }

    @NonNull
    @Override
    public Result doWork() {
        AppLogger.i(TAG, "Executing background FileWorker task...");
        return Result.success();
    }
}
