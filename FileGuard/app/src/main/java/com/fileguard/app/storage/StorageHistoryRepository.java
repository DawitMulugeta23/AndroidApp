package com.fileguard.app.storage;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.fileguard.app.database.DatabaseContract;
import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.utils.AppLogger;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/**
 * Repository managing persistent daily storage measurements in SQLite,
 * ensuring 90-day retention and duplicate daily measurement prevention.
 */
public class StorageHistoryRepository {

    private static final String TAG = "StorageHistoryRepository";
    private final DatabaseHelper dbHelper;
    private static final long NINETY_DAYS_MS = 90L * 24 * 60 * 60 * 1000;

    public static class HistoryRecord {
        private final String volumeId;
        private final String volumeName;
        private final String deviceType;
        private final long totalBytes;
        private final long usedBytes;
        private final long availableBytes;
        private final long timestamp;
        private final boolean isConnected;

        public HistoryRecord(String volumeId, String volumeName, String deviceType,
                             long totalBytes, long usedBytes, long availableBytes,
                             long timestamp, boolean isConnected) {
            this.volumeId = volumeId != null ? volumeId : "";
            this.volumeName = volumeName != null ? volumeName : "";
            this.deviceType = deviceType != null ? deviceType : "";
            this.totalBytes = Math.max(0, totalBytes);
            this.usedBytes = Math.max(0, usedBytes);
            this.availableBytes = Math.max(0, availableBytes);
            this.timestamp = timestamp;
            this.isConnected = isConnected;
        }

        public String getVolumeId() { return volumeId; }
        public String getVolumeName() { return volumeName; }
        public String getDeviceType() { return deviceType; }
        public long getTotalBytes() { return totalBytes; }
        public long getUsedBytes() { return usedBytes; }
        public long getAvailableBytes() { return availableBytes; }
        public long getTimestamp() { return timestamp; }
        public boolean isConnected() { return isConnected; }
    }

    public StorageHistoryRepository(DatabaseHelper dbHelper) {
        this.dbHelper = dbHelper;
    }

    public synchronized void recordDailyMeasurement(StorageDeviceDetector.StorageDeviceRecord record) {
        if (record == null || record.getTotalBytes() <= 0) return;

        try {
            SQLiteDatabase db = dbHelper.getWritableDatabase();
            long now = System.currentTimeMillis();

            // Check if a record for this volume already exists today (duplicate daily prevention)
            long startOfDay = getStartOfDay(now);
            String[] projection = new String[]{DatabaseContract.StorageDeviceHistoryTable.COLUMN_ID};
            String selection = DatabaseContract.StorageDeviceHistoryTable.COLUMN_VOLUME_ID + " = ? AND " +
                               DatabaseContract.StorageDeviceHistoryTable.COLUMN_TIMESTAMP + " >= ?";
            String[] selectionArgs = new String[]{record.getVolumeId(), String.valueOf(startOfDay)};

            try (Cursor cursor = db.query(DatabaseContract.StorageDeviceHistoryTable.TABLE_NAME, projection, selection, selectionArgs, null, null, null)) {
                if (cursor != null && cursor.getCount() > 0) {
                    // Already recorded today, skip insertion
                    return;
                }
            }

            ContentValues values = new ContentValues();
            values.put(DatabaseContract.StorageDeviceHistoryTable.COLUMN_VOLUME_ID, record.getVolumeId());
            values.put(DatabaseContract.StorageDeviceHistoryTable.COLUMN_VOLUME_NAME, record.getVolumeName());
            values.put(DatabaseContract.StorageDeviceHistoryTable.COLUMN_DEVICE_TYPE, record.getDeviceType().name());
            values.put(DatabaseContract.StorageDeviceHistoryTable.COLUMN_TOTAL_BYTES, record.getTotalBytes());
            values.put(DatabaseContract.StorageDeviceHistoryTable.COLUMN_USED_BYTES, record.getUsedBytes());
            values.put(DatabaseContract.StorageDeviceHistoryTable.COLUMN_AVAILABLE_BYTES, record.getFreeBytes());
            values.put(DatabaseContract.StorageDeviceHistoryTable.COLUMN_TIMESTAMP, now);
            values.put(DatabaseContract.StorageDeviceHistoryTable.COLUMN_IS_CONNECTED, record.isMounted() ? 1 : 0);

            db.insert(DatabaseContract.StorageDeviceHistoryTable.TABLE_NAME, null, values);

            // Prune records older than 90 days
            long cutoff = now - NINETY_DAYS_MS;
            db.delete(DatabaseContract.StorageDeviceHistoryTable.TABLE_NAME,
                    DatabaseContract.StorageDeviceHistoryTable.COLUMN_TIMESTAMP + " < ?",
                    new String[]{String.valueOf(cutoff)});

        } catch (Exception e) {
            AppLogger.e(TAG, "Error recording daily storage measurement", e);
        }
    }

    public List<HistoryRecord> getHistoryForPeriod(int days) {
        List<HistoryRecord> history = new ArrayList<>();
        try {
            SQLiteDatabase db = dbHelper.getReadableDatabase();
            long cutoff = System.currentTimeMillis() - (days * 24L * 60 * 60 * 1000);

            String selection = DatabaseContract.StorageDeviceHistoryTable.COLUMN_TIMESTAMP + " >= ?";
            String[] selectionArgs = new String[]{String.valueOf(cutoff)};
            String orderBy = DatabaseContract.StorageDeviceHistoryTable.COLUMN_TIMESTAMP + " ASC";

            try (Cursor cursor = db.query(DatabaseContract.StorageDeviceHistoryTable.TABLE_NAME, null, selection, selectionArgs, null, null, orderBy)) {
                if (cursor != null && cursor.moveToFirst()) {
                    int volIdCol = cursor.getColumnIndexOrThrow(DatabaseContract.StorageDeviceHistoryTable.COLUMN_VOLUME_ID);
                    int volNameCol = cursor.getColumnIndexOrThrow(DatabaseContract.StorageDeviceHistoryTable.COLUMN_VOLUME_NAME);
                    int typeCol = cursor.getColumnIndexOrThrow(DatabaseContract.StorageDeviceHistoryTable.COLUMN_DEVICE_TYPE);
                    int totalCol = cursor.getColumnIndexOrThrow(DatabaseContract.StorageDeviceHistoryTable.COLUMN_TOTAL_BYTES);
                    int usedCol = cursor.getColumnIndexOrThrow(DatabaseContract.StorageDeviceHistoryTable.COLUMN_USED_BYTES);
                    int freeCol = cursor.getColumnIndexOrThrow(DatabaseContract.StorageDeviceHistoryTable.COLUMN_AVAILABLE_BYTES);
                    int timeCol = cursor.getColumnIndexOrThrow(DatabaseContract.StorageDeviceHistoryTable.COLUMN_TIMESTAMP);
                    int connCol = cursor.getColumnIndexOrThrow(DatabaseContract.StorageDeviceHistoryTable.COLUMN_IS_CONNECTED);

                    do {
                        history.add(new HistoryRecord(
                                cursor.getString(volIdCol),
                                cursor.getString(volNameCol),
                                cursor.getString(typeCol),
                                cursor.getLong(totalCol),
                                cursor.getLong(usedCol),
                                cursor.getLong(freeCol),
                                cursor.getLong(timeCol),
                                cursor.getInt(connCol) == 1
                        ));
                    } while (cursor.moveToNext());
                }
            }
        } catch (Exception e) {
            AppLogger.e(TAG, "Error fetching storage history for period: " + days, t -> AppLogger.e(TAG, "Error", t));
        }
        return history;
    }

    private long getStartOfDay(long timestamp) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(timestamp);
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        return cal.getTimeInMillis();
    }
}
