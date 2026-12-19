package com.fileguard.app.fragments;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.fileguard.app.R;
import com.fileguard.app.metadata.ImageMetadataResult;
import com.fileguard.app.utils.AppLogger;
import com.fileguard.app.viewmodels.ImagePrivacyViewModel;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;

/**
 * Fragment orchestrating Image EXIF Metadata Inspection, Privacy Cleaning, and Secure File Sharing workflows.
 */
public class ImagePrivacyDashboardFragment extends BaseFragment {

    private static final String TAG = "ImagePrivacyDashboardFragment";

    private ImagePrivacyViewModel viewModel;

    private TextView tvScannedCount;
    private TextView tvGpsCount;
    private TextView tvCameraCount;
    private TextView tvStatusText;
    private LinearProgressIndicator progressPrivacy;

    private View btnScanImages;
    private View btnInspectImage;
    private View btnCleanMetadata;
    private View btnSecureShare;

    private ActivityResultLauncher<Intent> inspectImageLauncher;
    private ActivityResultLauncher<Intent> cleanSourceLauncher;
    private ActivityResultLauncher<Intent> cleanDestFolderLauncher;
    private ActivityResultLauncher<Intent> shareSourceLauncher;
    private ActivityResultLauncher<Intent> shareDestFolderLauncher;

    private Uri pendingCleanSourceUri;
    private Uri pendingShareSourceUri;
    private int pendingShareMode = 0; // 0 = Standard, 1 = Encrypted, 2 = Cleaned Image

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_image_privacy, container, false);
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setupPickers();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        viewModel = new ViewModelProvider(this).get(ImagePrivacyViewModel.class);

        initViews(view);
        setupActions();
        observeViewModel();
    }

    private void setupPickers() {
        inspectImageLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                        Uri uri = result.getData().getData();
                        if (uri != null) {
                            viewModel.inspectImageMetadata(uri);
                        }
                    }
                }
        );

        cleanSourceLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                        pendingCleanSourceUri = result.getData().getData();
                        if (pendingCleanSourceUri != null) {
                            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
                            cleanDestFolderLauncher.launch(intent);
                        }
                    }
                }
        );

        cleanDestFolderLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                        Uri destFolder = result.getData().getData();
                        if (destFolder != null && pendingCleanSourceUri != null) {
                            Uri cleanOutputUri = Uri.withAppendedPath(destFolder, "cleaned_" + System.currentTimeMillis() + ".jpg");
                            viewModel.cleanImageMetadata(pendingCleanSourceUri, cleanOutputUri, true, true, true, () ->
                                    requireActivity().runOnUiThread(() ->
                                            Toast.makeText(requireContext(), "Sensitive EXIF metadata removed and verified clean", Toast.LENGTH_SHORT).show()));
                        }
                    }
                }
        );

        shareSourceLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                        pendingShareSourceUri = result.getData().getData();
                        if (pendingShareSourceUri != null) {
                            showShareOptionsDialog();
                        }
                    }
                }
        );

        shareDestFolderLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                        Uri destFolder = result.getData().getData();
                        if (destFolder != null && pendingShareSourceUri != null) {
                            if (pendingShareMode == 1) { // Encrypted Share
                                promptSharePasswordAndExecute(destFolder);
                            } else if (pendingShareMode == 2) { // Cleaned Image Share
                                viewModel.shareCleaned(pendingShareSourceUri, destFolder);
                            }
                        }
                    }
                }
        );
    }

    private void initViews(View view) {
        MaterialToolbar toolbar = view.findViewById(R.id.privacy_toolbar);
        if (toolbar != null) {
            toolbar.setNavigationIcon(R.drawable.ic_check_circle);
        }

        tvScannedCount = view.findViewById(R.id.tv_stat_scanned_images);
        tvGpsCount = view.findViewById(R.id.tv_stat_gps_images);
        tvCameraCount = view.findViewById(R.id.tv_stat_camera_images);

        tvStatusText = view.findViewById(R.id.tv_privacy_status);
        progressPrivacy = view.findViewById(R.id.progress_privacy);

        btnScanImages = view.findViewById(R.id.btn_scan_images);
        btnInspectImage = view.findViewById(R.id.btn_inspect_image);
        btnCleanMetadata = view.findViewById(R.id.btn_clean_metadata);
        btnSecureShare = view.findViewById(R.id.btn_secure_share);
    }

    private void setupActions() {
        if (btnScanImages != null) {
            btnScanImages.setOnClickListener(v -> viewModel.scanAndAnalyzeDeviceImages());
        }

        if (btnInspectImage != null) {
            btnInspectImage.setOnClickListener(v -> {
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("image/*");
                inspectImageLauncher.launch(intent);
            });
        }

        if (btnCleanMetadata != null) {
            btnCleanMetadata.setOnClickListener(v -> {
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("image/*");
                cleanSourceLauncher.launch(intent);
            });
        }

        if (btnSecureShare != null) {
            btnSecureShare.setOnClickListener(v -> {
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("*/*");
                shareSourceLauncher.launch(intent);
            });
        }
    }

    private void observeViewModel() {
        viewModel.getScannedImagesCount().observe(getViewLifecycleOwner(), count -> {
            if (tvScannedCount != null) tvScannedCount.setText(String.valueOf(count));
        });

        viewModel.getGpsImagesCount().observe(getViewLifecycleOwner(), count -> {
            if (tvGpsCount != null) tvGpsCount.setText(String.valueOf(count));
        });

        viewModel.getCameraImagesCount().observe(getViewLifecycleOwner(), count -> {
            if (tvCameraCount != null) tvCameraCount.setText(String.valueOf(count));
        });

        viewModel.getIsProcessing().observe(getViewLifecycleOwner(), processing -> {
            boolean active = Boolean.TRUE.equals(processing);
            if (progressPrivacy != null) progressPrivacy.setVisibility(active ? View.VISIBLE : View.GONE);
            if (btnScanImages != null) btnScanImages.setEnabled(!active);
        });

        viewModel.getStatusText().observe(getViewLifecycleOwner(), status -> {
            if (tvStatusText != null) tvStatusText.setText(status);
        });

        viewModel.getSelectedMetadataResult().observe(getViewLifecycleOwner(), result -> {
            if (result != null) {
                showMetadataDetailsDialog(result);
            }
        });

        viewModel.getErrorMessage().observe(getViewLifecycleOwner(), err -> {
            if (err != null) Toast.makeText(requireContext(), err, Toast.LENGTH_LONG).show();
        });
    }

    private void showMetadataDetailsDialog(ImageMetadataResult result) {
        View dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_image_metadata_details, null);

        TextView tvTitle = dialogView.findViewById(R.id.tv_meta_dialog_title);
        TextView tvRisk = dialogView.findViewById(R.id.tv_meta_risk_badge);
        ImageView ivPreview = dialogView.findViewById(R.id.iv_meta_preview);
        TextView tvGps = dialogView.findViewById(R.id.tv_meta_gps_info);
        TextView tvCamera = dialogView.findViewById(R.id.tv_meta_camera_info);
        TextView tvCapture = dialogView.findViewById(R.id.tv_meta_capture_info);

        if (tvTitle != null && result.getFileUri() != null) {
            tvTitle.setText(result.getFileUri().getLastPathSegment());
        }
        if (tvRisk != null) {
            tvRisk.setText(result.getPrivacyRiskLevel() + " PRIVACY RISK");
        }
        if (ivPreview != null && result.getFileUri() != null) {
            try {
                ivPreview.setImageURI(result.getFileUri());
            } catch (Exception ignored) {
            }
        }
        if (tvGps != null) {
            tvGps.setText(result.hasGps() ?
                    "Latitude: " + result.getGpsLatitude() + " • Longitude: " + result.getGpsLongitude() :
                    "No GPS location metadata found");
        }
        if (tvCamera != null) {
            tvCamera.setText(result.hasCameraMetadata() ?
                    "Make: " + result.getCameraMake() + " • Model: " + result.getCameraModel() + " • Software: " + result.getSoftware() :
                    "No camera identity metadata found");
        }
        if (tvCapture != null) {
            tvCapture.setText(result.hasCaptureTimestamp() ?
                    "Captured: " + result.getDateTimeOriginal() + " • ISO: " + result.getIso() + " • Aperture: " + result.getAperture() :
                    "No capture timestamp metadata found");
        }

        new MaterialAlertDialogBuilder(requireContext())
                .setView(dialogView)
                .setPositiveButton("OK", null)
                .show();
    }

    private void showShareOptionsDialog() {
        View dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_secure_file_share, null);

        androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext())
                .setView(dialogView)
                .create();

        dialogView.findViewById(R.id.btn_share_standard).setOnClickListener(v -> {
            dialog.dismiss();
            viewModel.shareStandard(pendingShareSourceUri, "*/*");
        });

        dialogView.findViewById(R.id.btn_share_cleaned).setOnClickListener(v -> {
            dialog.dismiss();
            pendingShareMode = 2;
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
            shareDestFolderLauncher.launch(intent);
        });

        dialogView.findViewById(R.id.btn_share_encrypted).setOnClickListener(v -> {
            dialog.dismiss();
            pendingShareMode = 1;
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
            shareDestFolderLauncher.launch(intent);
        });

        dialog.show();
    }

    private void promptSharePasswordAndExecute(Uri destFolderUri) {
        EditText etPwd = new EditText(requireContext());
        etPwd.setHint("Sharing Password");

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Password-Protected Share")
                .setMessage("Enter a password to encrypt the file before sharing:")
                .setView(etPwd)
                .setPositiveButton("Encrypt & Share", (dialog, which) -> {
                    String p = etPwd.getText().toString();
                    if (!p.isEmpty()) {
                        viewModel.shareEncrypted(pendingShareSourceUri, destFolderUri, p.toCharArray());
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
