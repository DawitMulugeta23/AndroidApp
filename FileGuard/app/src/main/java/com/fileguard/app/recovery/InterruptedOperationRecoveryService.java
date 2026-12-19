package com.fileguard.app.recovery;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.fileguard.app.database.DatabaseContract;
import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.utils.AppLogger;

import java.io.File;

/**
 * Service recovering operations interrupted by app termination, device restarts, or worker interruptions.
 * Inspects persisted checkpoints and safely completes or cleans up incomplete output files.
 */
public class InterruptedOperationRecoveryService {

    private static final String TAG = "InterruptedOperationRecoveryService";

    public static void saveCheckpoint(Context context, String opId, int checkpointNo, long bytesProcessed, String tempOutputRef) {
        if (context == null || opId == null) return;
        try {
            SQLiteDatabase db = DatabaseHelper.getInstance(context).getWritableDatabase();
            ContentValues v = new ContentValues();
            v.put(DatabaseContract.OperationCheckpointsTable.COLUMN_OPERATION_IDENTIFIER, opId);
            v.put(DatabaseContract.OperationCheckpointsTable.COLUMN_CHECKPOINT_NUMBER, checkpointNo);
            v.put(DatabaseContract.OperationCheckpointsTable.COLUMN_BYTES_PROCESSED, bytesProcessed);
            v.put(DatabaseContract.OperationCheckpointsTable.COLUMN_TEMPORARY_OUTPUT_REFERENCE, tempOutputRef != null ? tempOutputRef : "");
            v.put(DatabaseContract.OperationCheckpointsTable.COLUMN_CHECKPOINT_STATE, "IN_PROGRESS");
            v.put(DatabaseContract.OperationCheckpointsTable.COLUMN_CREATED_AT, System.currentTimeMillis());

            db.insert(DatabaseContract.OperationCheckpointsTable.TABLE_NAME, null, v);
        } catch (Exception e) {
            AppLogger.e(TAG, "Error saving operation checkpoint", e);
        }
    }

    public static int recoverInterruptedOperations(Context context) {
        if (context == null) return 0;
        int recoveredCount = 0;

        try {
            SQLiteDatabase db = DatabaseHelper.getInstance(context).getWritableDatabase();
            try (Cursor cursor = db.query(
                    DatabaseContract.OperationCheckpointsTable.TABLE_NAME,
                    null,
                    DatabaseContract.OperationCheckpointsTable.COLUMN_CHECKPOINT_STATE + " = ?",
                    new String[]{"IN_PROGRESS"},
                    null, null, null)) {

                if (cursor != null && cursor.moveToFirst()) {
                    int tempCol = cursor.getColumnIndexOrThrow(DatabaseContract.OperationCheckpointsTable.COLUMN_TEMPORARY_OUTPUT_REFERENCE);
                    int idCol = cursor.getColumnIndexOrThrow(DatabaseContract.OperationCheckpointsTable.COLUMN_ID);

                    do {
                        String tempPath = cursor.getString(tempCol);
                        long rowId = cursor.getLong(idCol);

                        // Clean up temporary output file safely if left incomplete
                        if (tempPath != null && !tempPath.isEmpty()) {
                            File f = new File(tempPath);
                            if (f.exists()) {
                                boolean deleted = f.delete();
                                AppLogger.i(TAG, "Cleaned up incomplete temporary recovery file: " + tempPath + " (Deleted=" + deleted + ")");
                            }
                        }

                        ContentValues v = new ContentValues();
                        v.put(DatabaseContract.OperationCheckpointsTable.COLUMN_CHECKPOINT_STATE, "CLEANED_UP");
                        db.update(DatabaseContract.OperationCheckpointsTable.TABLE_NAME, v,
                                DatabaseContract.OperationCheckpointsTable.COLUMN_ID + " = ?",
                                new String[]{String.valueOf(rowId)});

                        recoveredCount++;
                    } while (cursor.moveToNext());
                }
            }

            AppLogger.i(TAG, "Completed Interrupted Operation Recovery. Cleaned " + recoveredCount + " stale checkpoints.");

        } catch (Exception e) {
            AppLogger.e(TAG, "Error performing interrupted operation recovery", e);
        }
        return recoveredCount;
    }
}
