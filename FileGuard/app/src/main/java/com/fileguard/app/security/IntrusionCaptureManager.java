package com.fileguard.app.security;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;

import com.fileguard.app.R;

import java.io.File;

public final class IntrusionCaptureManager {
    private static final String CHANNEL_ID = "fileguard_intrusions";
    private static final int NOTIFICATION_ID = 4201;
    private static final String PREFS = "fileguard_intrusion";
    private static final String WRONG_ATTEMPTS = "wrong_attempts";

    public static boolean onWrongPassword(Context context) {
        android.content.SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        int count = prefs.getInt(WRONG_ATTEMPTS, 0) + 1;
        prefs.edit().putInt(WRONG_ATTEMPTS, count).apply();
        showNotification(context, count);
        return count >= 2;
    }

    public static void reset(Context context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .remove(WRONG_ATTEMPTS).apply();
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID);
    }

    public static Intent createFrontCameraIntent(Context context) {
        File directory = new File(context.getCacheDir(), "intrusion_captures");
        if (!directory.exists()) directory.mkdirs();
        File image = new File(directory, "intrusion_" + System.currentTimeMillis() + ".jpg");
        Uri uri = FileProvider.getUriForFile(context,
                context.getPackageName() + ".fileprovider", image);
        Intent intent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
        intent.putExtra(MediaStore.EXTRA_OUTPUT, uri);
        intent.putExtra(MediaStore.EXTRA_FINISH_ON_COMPLETION, true);
        intent.putExtra("android.intent.extras.CAMERA_FACING", 1);
        intent.putExtra("android.intent.extras.LENS_FACING_FRONT", 1);
        intent.putExtra("android.intent.extra.USE_FRONT_CAMERA", true);
        intent.putExtra("flash-mode", "on");
        intent.putExtra("android.intent.extra.LIGHT", "on");
        intent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        intent.setClipData(android.content.ClipData.newRawUri("intrusion_capture", uri));
        return intent;
    }

    public static boolean hasCameraPermission(Context context) {
        return ContextCompat.checkSelfPermission(context, android.Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED;
    }

    private static void showNotification(Context context, int count) {
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID,
                    "Unlock Alerts", NotificationManager.IMPORTANCE_HIGH);
            channel.setDescription("Alerts for repeated incorrect vault unlock attempts.");
            nm.createNotificationChannel(channel);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) return;
        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_security)
                .setContentTitle("Repeated unlock attempts")
                .setContentText(count + " incorrect vault unlock attempt" + (count == 1 ? "" : "s"))
                .setNumber(count)
                .setBadgeIconType(NotificationCompat.BADGE_ICON_SMALL)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setOnlyAlertOnce(false)
                .setAutoCancel(true);
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, builder.build());
    }
}
