package com.fileguard.app.workers;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.fileguard.app.R;
import com.fileguard.app.database.DatabaseContract;
import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.utils.AppLogger;

/**
 * WorkManager worker checking for expiring Password House credentials and posting local notifications without exposing secrets.
 */
public class PasswordExpirationNotificationWorker extends Worker {

    private static final String TAG = "PasswordExpirationNotificationWorker";
    private static final String CHANNEL_ID = "fileguard_password_reminders";

    public PasswordExpirationNotificationWorker(@NonNull Context context, @NonNull WorkerParameters workerParams) {
        super(context, workerParams);
    }

    @NonNull
    @Override
    public Result doWork() {
        AppLogger.i(TAG, "Executing PasswordExpirationNotificationWorker...");
        try {
            SQLiteDatabase db = DatabaseHelper.getInstance(getApplicationContext()).getReadableDatabase();
            long now = System.currentTimeMillis();

            try (Cursor c = db.query(
                    DatabaseContract.PasswordEntriesTable.TABLE_NAME,
                    new String[]{DatabaseContract.PasswordEntriesTable.COLUMN_TITLE, DatabaseContract.PasswordEntriesTable.COLUMN_EXPIRATION_TIMESTAMP},
                    DatabaseContract.PasswordEntriesTable.COLUMN_EXPIRATION_TIMESTAMP + " > 0 AND " + DatabaseContract.PasswordEntriesTable.COLUMN_EXPIRATION_TIMESTAMP + " <= ?",
                    new String[]{String.valueOf(now + (7L * 24 * 60 * 60 * 1000))},
                    null, null, null)) {

                if (c != null && c.moveToFirst()) {
                    int titleCol = c.getColumnIndexOrThrow(DatabaseContract.PasswordEntriesTable.COLUMN_TITLE);
                    int expCol = c.getColumnIndexOrThrow(DatabaseContract.PasswordEntriesTable.COLUMN_EXPIRATION_TIMESTAMP);

                    int count = 0;
                    do {
                        String title = c.getString(titleCol);
                        long exp = c.getLong(expCol);
                        postNotification(title, exp <= now);
                        count++;
                    } while (c.moveToNext());

                    AppLogger.i(TAG, "Posted " + count + " password expiration reminders.");
                }
            }

            return Result.success();
        } catch (Exception e) {
            AppLogger.e(TAG, "PasswordExpirationNotificationWorker failed", e);
            return Result.failure();
        }
    }

    private void postNotification(String title, boolean isExpired) {
        NotificationManager nm = (NotificationManager) getApplicationContext().getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID, "Password Reminders", NotificationManager.IMPORTANCE_DEFAULT);
            nm.createNotificationChannel(channel);
        }

        String msg = isExpired ? "Credential '" + title + "' has expired. Please update it." : "Credential '" + title + "' will expire soon.";

        NotificationCompat.Builder builder = new NotificationCompat.Builder(getApplicationContext(), CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_security)
                .setContentTitle(isExpired ? "Password Expired" : "Password Expiring Soon")
                .setContentText(msg)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true);

        nm.notify((int) System.currentTimeMillis(), builder.build());
    }
}
