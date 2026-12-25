package com.fileguard.app.fragments;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.fileguard.app.R;
import com.fileguard.app.security.IntrusionCaptureManager;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.button.MaterialButton;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * BottomSheetDialogFragment presenting system alerts and operational activity logs.
 */
public class NotificationsBottomSheet extends BottomSheetDialogFragment {

    private View cardIntrusion;
    private ImageView ivCapturedPhoto;
    private TextView tvAttemptedFile;
    private TextView tvIntrusionTime;
    private MaterialButton btnRemoveNotification;
    private View emptyState;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.bottom_sheet_notifications, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        cardIntrusion = view.findViewById(R.id.card_intrusion_alert);
        ivCapturedPhoto = view.findViewById(R.id.iv_captured_photo);
        tvAttemptedFile = view.findViewById(R.id.tv_attempted_file_name);
        tvIntrusionTime = view.findViewById(R.id.tv_intrusion_time);
        btnRemoveNotification = view.findViewById(R.id.btn_remove_notification);
        emptyState = view.findViewById(R.id.layout_notifications_empty);

        loadLatestIntrusionPhoto();

        if (btnRemoveNotification != null) {
            btnRemoveNotification.setOnClickListener(v -> {
                if (getContext() != null) {
                    IntrusionCaptureManager.clearLatestCapture(requireContext());
                    Toast.makeText(requireContext(), "Notification and captured photo removed", Toast.LENGTH_SHORT).show();
                    loadLatestIntrusionPhoto();
                }
            });
        }
    }

    private void loadLatestIntrusionPhoto() {
        if (getContext() == null) return;
        File photoFile = IntrusionCaptureManager.getLatestCaptureFile(requireContext());
        if (photoFile != null && photoFile.exists() && photoFile.length() > 0) {
            Bitmap bitmap = BitmapFactory.decodeFile(photoFile.getAbsolutePath());
            if (bitmap != null) {
                if (ivCapturedPhoto != null) ivCapturedPhoto.setImageBitmap(bitmap);
                String fileName = IntrusionCaptureManager.getLatestAttemptedFile(requireContext());
                if (tvAttemptedFile != null) {
                    tvAttemptedFile.setText("Target File: " + fileName);
                }
                if (tvIntrusionTime != null) {
                    String timeStr = new SimpleDateFormat("MMM dd, yyyy - hh:mm a", Locale.getDefault())
                            .format(new Date(photoFile.lastModified()));
                    tvIntrusionTime.setText("Captured on: " + timeStr);
                }
                if (cardIntrusion != null) cardIntrusion.setVisibility(View.VISIBLE);
                if (emptyState != null) emptyState.setVisibility(View.GONE);
                return;
            }
        }
        if (cardIntrusion != null) cardIntrusion.setVisibility(View.GONE);
        if (emptyState != null) emptyState.setVisibility(View.VISIBLE);
    }
}
