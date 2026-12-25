package com.fileguard.app.security;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageFormat;
import android.graphics.SurfaceTexture;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.TotalCaptureResult;
import android.media.Image;
import android.media.ImageReader;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.view.Surface;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.fileguard.app.R;
import com.fileguard.app.activities.AppLockActivity;
import com.fileguard.app.activities.MainActivity;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.List;

public final class IntrusionCaptureManager {
    private static final String CHANNEL_ID = "fileguard_intrusions";
    private static final int NOTIFICATION_ID = 4201;
    private static final String PREFS = "fileguard_intrusion";
    private static final String WRONG_ATTEMPTS = "wrong_attempts";
    private static final String LAST_TARGET_FILE = "last_target_file";
    private static final String PENDING_OPEN_NOTIFICATIONS = "pending_open_notifications";
    private static final String ALERT_COUNT = "alert_count";
    private static final String LAST_INTRUSION_TIME = "last_intrusion_time";

    public interface OnCaptureCompleteListener {
        void onCaptureComplete(File captureFile, Bitmap photo);
    }

    public static boolean handleWrongPassword(Context context, String targetFileName) {
        if (context == null) return false;
        AppLockManager lockManager = new AppLockManager(context);

        String safeFileName = (targetFileName != null && !targetFileName.trim().isEmpty())
                ? targetFileName.trim()
                : "Protected File";

        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        int count = prefs.getInt(WRONG_ATTEMPTS, 0) + 1;
        prefs.edit()
                .putInt(WRONG_ATTEMPTS, count)
                .putString(LAST_TARGET_FILE, safeFileName)
                .apply();

        // Trigger ONLY after 2 failed attempts
        if (count < 2) {
            return false;
        }

        int newAlertCount = prefs.getInt(ALERT_COUNT, 0) + 1;
        prefs.edit()
                .putBoolean(PENDING_OPEN_NOTIFICATIONS, true)
                .putInt(ALERT_COUNT, newAlertCount)
                .putLong(LAST_INTRUSION_TIME, System.currentTimeMillis())
                .apply();

        Runnable performLockAndNotifyAction = () -> {
            if (hasCameraPermission(context)) {
                captureSilentSelfie(context, (captureFile, photo) -> new Handler(Looper.getMainLooper()).post(() -> {
                    showNotificationWithPhoto(context, count, photo, safeFileName);

                    if (lockManager.isEnabled()) {
                        lockManager.markLockedImmediately();
                        Intent lockIntent = new Intent(context, AppLockActivity.class);
                        lockIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                        context.startActivity(lockIntent);
                    }
                }));
            } else {
                showNotificationWithPhoto(context, count, null, safeFileName);
                if (lockManager.isEnabled()) {
                    lockManager.markLockedImmediately();
                    Intent lockIntent = new Intent(context, AppLockActivity.class);
                    lockIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                    context.startActivity(lockIntent);
                }
            }
        };

        if (Looper.myLooper() == Looper.getMainLooper()) {
            performLockAndNotifyAction.run();
        } else {
            new Handler(Looper.getMainLooper()).post(performLockAndNotifyAction);
        }

        return true;
    }

    public static boolean handleWrongPassword(Context context) {
        return handleWrongPassword(context, "Protected File");
    }

    public static boolean onWrongPassword(Context context) {
        return handleWrongPassword(context);
    }

    public static boolean onWrongPassword(Context context, String targetFileName) {
        return handleWrongPassword(context, targetFileName);
    }

    public static void reset(Context context) {
        if (context == null) return;
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .remove(WRONG_ATTEMPTS).apply();
    }

    public static void clearLatestCapture(Context context) {
        if (context == null) return;
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .remove(WRONG_ATTEMPTS)
                .remove(ALERT_COUNT)
                .remove(PENDING_OPEN_NOTIFICATIONS)
                .remove(LAST_INTRUSION_TIME)
                .remove(LAST_TARGET_FILE)
                .apply();
        File dir = new File(context.getFilesDir(), "intrusion_captures");
        if (dir.exists()) {
            File[] files = dir.listFiles((d, name) -> name.endsWith(".jpg"));
            if (files != null) {
                for (File f : files) {
                    f.delete();
                }
            }
        }
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID);
    }

    public static boolean consumePendingOpenNotifications(Context context) {
        if (context == null) return false;
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        boolean pending = prefs.getBoolean(PENDING_OPEN_NOTIFICATIONS, false);
        if (pending) {
            prefs.edit().putBoolean(PENDING_OPEN_NOTIFICATIONS, false).apply();
        }
        return pending;
    }

    public static int getNotificationCount(Context context) {
        if (context == null) return 0;
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        int alertCount = Math.max(0, prefs.getInt(ALERT_COUNT, 0));
        if (alertCount > 0) {
            return alertCount;
        }
        File latest = getLatestCaptureFile(context);
        return (latest != null && latest.exists() && latest.length() > 0) ? 1 : 0;
    }

    public static long getLatestIntrusionTime(Context context) {
        if (context == null) return 0L;
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        long saved = prefs.getLong(LAST_INTRUSION_TIME, 0L);
        if (saved > 0L) return saved;
        File latest = getLatestCaptureFile(context);
        return (latest != null && latest.exists()) ? latest.lastModified() : 0L;
    }

    public static File getLatestCaptureFile(Context context) {
        if (context == null) return null;
        File dir = new File(context.getFilesDir(), "intrusion_captures");
        if (!dir.exists()) return null;
        File[] files = dir.listFiles((d, name) -> name.endsWith(".jpg"));
        if (files == null || files.length == 0) return null;
        Arrays.sort(files, (f1, f2) -> Long.compare(f2.lastModified(), f1.lastModified()));
        return files[0];
    }

    public static String getLatestAttemptedFile(Context context) {
        if (context == null) return "Protected File";
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(LAST_TARGET_FILE, "Protected File");
    }

    public static boolean hasCameraPermission(Context context) {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED;
    }

    private static void captureSilentSelfie(Context context, OnCaptureCompleteListener listener) {
        HandlerThread thread = new HandlerThread("CameraBackgroundThread");
        thread.start();
        Handler backgroundHandler = new Handler(thread.getLooper());

        backgroundHandler.post(() -> {
            try {
                CameraManager manager = (CameraManager) context.getSystemService(Context.CAMERA_SERVICE);
                if (manager == null) {
                    thread.quitSafely();
                    if (listener != null) listener.onCaptureComplete(null, null);
                    return;
                }

                String frontCameraId = null;
                for (String id : manager.getCameraIdList()) {
                    CameraCharacteristics characteristics = manager.getCameraCharacteristics(id);
                    Integer facing = characteristics.get(CameraCharacteristics.LENS_FACING);
                    if (facing != null && facing == CameraCharacteristics.LENS_FACING_FRONT) {
                        frontCameraId = id;
                        break;
                    }
                }
                if (frontCameraId == null) {
                    thread.quitSafely();
                    if (listener != null) listener.onCaptureComplete(null, null);
                    return;
                }

                ImageReader imageReader = ImageReader.newInstance(640, 480, ImageFormat.JPEG, 1);
                File captureFile = getNewCaptureFile(context);

                imageReader.setOnImageAvailableListener(reader -> {
                    Bitmap capturedBitmap = null;
                    try (Image image = reader.acquireLatestImage()) {
                        if (image != null) {
                            ByteBuffer buffer = image.getPlanes()[0].getBuffer();
                            byte[] bytes = new byte[buffer.remaining()];
                            buffer.get(bytes);
                            try (FileOutputStream fos = new FileOutputStream(captureFile)) {
                                fos.write(bytes);
                            }
                            capturedBitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
                        }
                    } catch (Exception ignored) {
                    } finally {
                        try { imageReader.close(); } catch (Exception ignored) {}
                        thread.quitSafely();
                        if (listener != null) {
                            listener.onCaptureComplete(captureFile, capturedBitmap);
                        }
                    }
                }, backgroundHandler);

                manager.openCamera(frontCameraId, new CameraDevice.StateCallback() {
                    @Override
                    public void onOpened(@NonNull CameraDevice camera) {
                        try {
                            Surface captureSurface = imageReader.getSurface();
                            SurfaceTexture dummyTexture = new SurfaceTexture(10);
                            Surface dummySurface = new Surface(dummyTexture);

                            List<Surface> targets = Arrays.asList(captureSurface, dummySurface);
                            camera.createCaptureSession(targets, new CameraCaptureSession.StateCallback() {
                                @Override
                                public void onConfigured(@NonNull CameraCaptureSession session) {
                                    try {
                                        CaptureRequest.Builder builder = camera.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE);
                                        builder.addTarget(captureSurface);
                                        session.capture(builder.build(), new CameraCaptureSession.CaptureCallback() {
                                            @Override
                                            public void onCaptureCompleted(@NonNull CameraCaptureSession session,
                                                                           @NonNull CaptureRequest request,
                                                                           @NonNull TotalCaptureResult result) {
                                                try {
                                                    camera.close();
                                                    dummyTexture.release();
                                                    dummySurface.release();
                                                } catch (Exception ignored) {}
                                            }
                                        }, backgroundHandler);
                                    } catch (Exception e) {
                                        try { camera.close(); } catch (Exception ignored) {}
                                        thread.quitSafely();
                                        if (listener != null) listener.onCaptureComplete(null, null);
                                    }
                                }

                                @Override
                                public void onConfigureFailed(@NonNull CameraCaptureSession session) {
                                    try { camera.close(); } catch (Exception ignored) {}
                                    thread.quitSafely();
                                    if (listener != null) listener.onCaptureComplete(null, null);
                                }
                            }, backgroundHandler);
                        } catch (Exception e) {
                            try { camera.close(); } catch (Exception ignored) {}
                            thread.quitSafely();
                            if (listener != null) listener.onCaptureComplete(null, null);
                        }
                    }

                    @Override
                    public void onDisconnected(@NonNull CameraDevice camera) {
                        try { camera.close(); } catch (Exception ignored) {}
                        thread.quitSafely();
                        if (listener != null) listener.onCaptureComplete(null, null);
                    }

                    @Override
                    public void onError(@NonNull CameraDevice camera, int error) {
                        try { camera.close(); } catch (Exception ignored) {}
                        thread.quitSafely();
                        if (listener != null) listener.onCaptureComplete(null, null);
                    }
                }, backgroundHandler);
            } catch (SecurityException e) {
                thread.quitSafely();
                if (listener != null) listener.onCaptureComplete(null, null);
            } catch (Exception e) {
                thread.quitSafely();
                if (listener != null) listener.onCaptureComplete(null, null);
            }
        });
    }

    private static File getNewCaptureFile(Context context) {
        File directory = new File(context.getFilesDir(), "intrusion_captures");
        if (!directory.exists()) directory.mkdirs();
        return new File(directory, "intrusion_" + System.currentTimeMillis() + ".jpg");
    }

    private static void showNotificationWithPhoto(Context context, int count, Bitmap photo, String targetFileName) {
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID,
                    "Intrusion Alerts", NotificationManager.IMPORTANCE_HIGH);
            channel.setDescription("Alerts displaying captured intruder photo on failed unlock attempts.");
            channel.setLockscreenVisibility(NotificationCompat.VISIBILITY_PUBLIC);
            nm.createNotificationChannel(channel);
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) return;

        Intent mainIntent = new Intent(context, MainActivity.class);
        mainIntent.putExtra("extra_open_notifications", true);
        mainIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                context,
                0,
                mainIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        String displayName = (targetFileName != null && !targetFileName.trim().isEmpty())
                ? targetFileName.trim()
                : "Protected File";

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_security)
                .setContentTitle("Intruder Selfie Captured!")
                .setContentText("Attempted file: " + displayName + " (" + count + " failed tries)")
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true);

        if (photo != null) {
            builder.setLargeIcon(photo)
                   .setStyle(new NotificationCompat.BigPictureStyle()
                           .bigPicture(photo)
                           .bigLargeIcon((Bitmap) null)
                           .setBigContentTitle("Intruder Photo: " + displayName)
                           .setSummaryText("Target: " + displayName + " • " + count + " failed attempts"));
        }

        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, builder.build());
    }
}
