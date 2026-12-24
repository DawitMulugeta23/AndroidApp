package com.fileguard.app.fragments;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.fileguard.app.R;
import com.fileguard.app.models.ScanConfiguration;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.slider.Slider;
import com.google.android.material.textfield.TextInputEditText;

/**
 * BottomSheetDialog enabling user configuration of duplicate scan controls,
 * similarity threshold percentage, and min/max file size filters with full validation.
 */
public class ScanConfigurationBottomSheet extends BottomSheetDialogFragment {

    public interface OnConfigAppliedListener {
        void onConfigApplied(ScanConfiguration config);
    }

    private ScanConfiguration config;
    private OnConfigAppliedListener listener;

    public static ScanConfigurationBottomSheet newInstance(ScanConfiguration currentConfig, OnConfigAppliedListener listener) {
        ScanConfigurationBottomSheet fragment = new ScanConfigurationBottomSheet();
        fragment.config = currentConfig != null ? currentConfig.copy() : new ScanConfiguration();
        fragment.listener = listener;
        return fragment;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.bottom_sheet_scan_configuration, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        if (config == null) config = ScanConfiguration.loadFromPrefs(requireContext());

        MaterialCheckBox cbExact = view.findViewById(R.id.cb_enable_exact_scan);
        MaterialCheckBox cbSimilarity = view.findViewById(R.id.cb_enable_similarity_scan);
        TextView tvThreshold = view.findViewById(R.id.tv_threshold_label);
        Slider slider = view.findViewById(R.id.slider_similarity_threshold);
        TextInputEditText etMinKb = view.findViewById(R.id.et_min_size_kb);
        TextInputEditText etMaxMb = view.findViewById(R.id.et_max_size_mb);
        TextView tvError = view.findViewById(R.id.tv_config_error);
        MaterialButton btnCancel = view.findViewById(R.id.btn_cancel_config);
        MaterialButton btnApply = view.findViewById(R.id.btn_apply_config);

        if (cbExact != null) cbExact.setChecked(config.isEnableExactScan());
        if (cbSimilarity != null) cbSimilarity.setChecked(config.isEnableSimilarityScan());

        if (slider != null) {
            float snapped = Math.round(config.getSimilarityThreshold() / 5.0) * 5.0f;
            snapped = Math.max(50f, Math.min(100f, snapped));
            slider.setValue(snapped);
            if (tvThreshold != null) tvThreshold.setText("Similarity Threshold: " + (int) snapped + "%");
            slider.setEnabled(config.isEnableSimilarityScan());

            slider.addOnChangeListener((s, value, fromUser) -> {
                if (tvThreshold != null) tvThreshold.setText("Similarity Threshold: " + (int) value + "%");
            });
        }

        if (cbSimilarity != null && slider != null) {
            cbSimilarity.setOnCheckedChangeListener((buttonView, isChecked) -> slider.setEnabled(isChecked));
        }

        if (etMinKb != null) {
            long minKb = config.getMinSizeBytes() / 1024L;
            etMinKb.setText(String.valueOf(minKb));
        }
        if (etMaxMb != null && config.getMaxSizeBytes() < Long.MAX_VALUE / 2) {
            long maxMb = Math.max(1L, config.getMaxSizeBytes() / (1024L * 1024L));
            etMaxMb.setText(String.valueOf(maxMb));
        }

        if (btnCancel != null) {
            btnCancel.setOnClickListener(v -> dismiss());
        }

        if (btnApply != null) {
            btnApply.setOnClickListener(v -> {
                if (tvError != null) {
                    tvError.setVisibility(View.GONE);
                    tvError.setText("");
                }

                ScanConfiguration updated = config.copy();
                if (cbExact != null) updated.setEnableExactScan(cbExact.isChecked());
                if (cbSimilarity != null) updated.setEnableSimilarityScan(cbSimilarity.isChecked());
                if (slider != null) updated.setSimilarityThreshold(slider.getValue());

                try {
                    String minStr = etMinKb != null && etMinKb.getText() != null ? etMinKb.getText().toString().trim() : "0";
                    long minKb = minStr.isEmpty() ? 0L : Long.parseLong(minStr);
                    if (minKb < 0) {
                        showError(tvError, "Minimum size cannot be negative.");
                        return;
                    }
                    updated.setMinSizeBytes(minKb * 1024L);
                } catch (NumberFormatException e) {
                    showError(tvError, "Enter a valid number for minimum size (KB).");
                    return;
                }

                try {
                    String maxStr = etMaxMb != null && etMaxMb.getText() != null ? etMaxMb.getText().toString().trim() : "";
                    if (maxStr.isEmpty()) {
                        updated.setMaxSizeBytes(Long.MAX_VALUE);
                    } else {
                        long maxMb = Long.parseLong(maxStr);
                        if (maxMb <= 0) {
                            showError(tvError, "Maximum size (MB) must be greater than 0 or left blank.");
                            return;
                        }
                        updated.setMaxSizeBytes(maxMb * 1024L * 1024L);
                    }
                } catch (NumberFormatException e) {
                    showError(tvError, "Enter a valid number for maximum size (MB).");
                    return;
                }

                String validationError = updated.validate();
                if (!validationError.isEmpty()) {
                    showError(tvError, validationError);
                    return;
                }

                updated.saveToPrefs(requireContext());
                if (listener != null) listener.onConfigApplied(updated);
                dismiss();
            });
        }
    }

    private void showError(@Nullable TextView tvError, String message) {
        if (tvError != null) {
            tvError.setText(message);
            tvError.setVisibility(View.VISIBLE);
        }
    }
}
