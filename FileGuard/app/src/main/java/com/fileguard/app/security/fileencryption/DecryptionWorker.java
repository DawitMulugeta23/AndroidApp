package com.fileguard.app.security.fileencryption;

import android.content.Context;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.fileguard.app.utils.AppLogger;

/**
 * WorkManager Worker executing deferred background file decryption tasks.
 */
public class DecryptionWorker extends Worker {

    private static final String TAG = "DecryptionWorker";

    public DecryptionWorker(@NonNull Context context, @NonNull WorkerParameters workerParams) {
        super(context, workerParams);
    }

    @NonNull
    @Override
    public Result doWork() {
        AppLogger.i(TAG, "Executing background DecryptionWorker...");
        String srcStr = getInputData().getString("src_uri");
        String destStr = getInputData().getString("dest_uri");
        String pwdStr = getInputData().getString("password");

        if (srcStr == null || destStr == null || pwdStr == null) {
            return Result.failure();
        }

        try {
            Uri srcUri = Uri.parse(srcStr);
            Uri destUri = Uri.parse(destStr);
            char[] password = pwdStr.toCharArray();

            DecryptionResult result = FileDecryptionManager.decryptFile(
                    getApplicationContext(), srcUri, destUri, password, null, null
            );

            if (result.isSuccess()) {
                return Result.success();
            } else {
                return Result.failure();
            }
        } catch (Exception e) {
            AppLogger.e(TAG, "Background DecryptionWorker failed", e);
            return Result.failure();
        }
    }
}
