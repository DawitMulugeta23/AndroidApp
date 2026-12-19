package com.fileguard.app.workers;

import android.content.Context;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.integrity.FileIntegrityBaseline;
import com.fileguard.app.integrity.FileIntegrityCheck;
import com.fileguard.app.integrity.FileIntegrityRepositoryImpl;
import com.fileguard.app.models.IntegrityStatus;
import com.fileguard.app.services.Sha256ChecksumService;
import com.fileguard.app.utils.AppLogger;

import java.util.List;

/**
 * WorkManager Worker executing background integrity verification scans against active baselines.
 */
public class IntegrityScanWorker extends Worker {

    private static final String TAG = "IntegrityScanWorker";

    public IntegrityScanWorker(@NonNull Context context, @NonNull WorkerParameters workerParams) {
        super(context, workerParams);
    }

    @NonNull
    @Override
    public Result doWork() {
        AppLogger.i(TAG, "Starting background IntegrityScanWorker...");
        try {
            FileIntegrityRepositoryImpl repo = new FileIntegrityRepositoryImpl(DatabaseHelper.getInstance(getApplicationContext()));
            List<FileIntegrityBaseline> activeBaselines = repo.getActiveBaselines();

            for (FileIntegrityBaseline baseline : activeBaselines) {
                if (isStopped()) {
                    AppLogger.w(TAG, "IntegrityScanWorker stopped by WorkManager.");
                    return Result.failure();
                }

                if (baseline == null || baseline.getFileReference().isEmpty()) continue;

                Uri uri = Uri.parse(baseline.getFileReference());
                Sha256ChecksumService.ChecksumResult result = Sha256ChecksumService.calculateChecksum(getApplicationContext(), uri, null);

                IntegrityStatus status;
                if (!result.isSuccess()) {
                    status = IntegrityStatus.INACCESSIBLE;
                } else if (baseline.getExpectedSha256().equalsIgnoreCase(result.getSha256Digest())) {
                    status = IntegrityStatus.VERIFIED;
                } else {
                    status = IntegrityStatus.MODIFIED; // Digest mismatch!
                }

                FileIntegrityCheck check = new FileIntegrityCheck(
                        0,
                        baseline.getId(),
                        baseline.getFileReference(),
                        result.getSha256Digest(),
                        result.getFileSizeBytes(),
                        status,
                        result.getDurationMillis(),
                        result.getErrorMessage(),
                        System.currentTimeMillis()
                );
                repo.logVerificationCheck(check);
            }

            AppLogger.i(TAG, "Background integrity scan completed on " + activeBaselines.size() + " active baselines.");
            return Result.success();

        } catch (Exception e) {
            AppLogger.e(TAG, "Background IntegrityScanWorker failed", e);
            return Result.failure();
        }
    }
}
