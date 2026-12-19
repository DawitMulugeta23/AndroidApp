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

/**
 * BottomSheetDialog enabling user configuration of duplicate scan controls,
 * category filters, size thresholds, and similarity algorithm percentages.
 */
public class ScanConfigurationBottomSheet extends BottomSheetDialogFragment {

    public interface OnConfigAppliedListener {
        void onConfigApplied(ScanConfiguration config);
    }

    private ScanConfiguration config;
    private OnConfigAppliedListener listener;

    public static ScanConfigurationBottomSheet newInstance(ScanConfiguration currentConfig, OnConfigAppliedListener listener) {
        ScanConfigurationBottomSheet fragment = new ScanConfigurationBottomSheet();
        fragment.config = currentConfig != null ? currentConfig : new ScanConfiguration();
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

        if (config == null) config = new ScanConfiguration();

        MaterialCheckBox cbExact = view.findViewById(R.id.cb_enable_exact_scan);
        MaterialCheckBox cbSimilarity = view.findViewById(R.id.cb_enable_similarity_scan);
        TextView tvThreshold = view.findViewById(R.id.tv_threshold_label);
        Slider slider = view.findViewById(R.id.slider_similarity_threshold);
        MaterialButton btnApply = view.findViewById(R.id.btn_apply_config);

        if (cbExact != null) cbExact.setChecked(config.isEnableExactScan());
        if (cbSimilarity != null) cbSimilarity.setChecked(config.isEnableSimilarityScan());
        if (slider != null) {
            slider.setValue((float) config.getSimilarityThreshold());
            if (tvThreshold != null) tvThreshold.setText("Similarity Threshold: " + (int) config.getSimilarityThreshold() + "%");

            slider.addOnChangeListener((slider1, value, fromUser) -> {
                if (tvThreshold != null) tvThreshold.setText("Similarity Threshold: " + (int) value + "%");
            });
        }

        if (btnApply != null) {
            btnApply.setOnClickListener(v -> {
                if (cbExact != null) config.setEnableExactScan(cbExact.isChecked());
                if (cbSimilarity != null) config.setEnableSimilarityScan(cbSimilarity.isChecked());
                if (slider != null) config.setSimilarityThreshold(slider.getValue());

                if (listener != null) listener.onConfigApplied(config);
                dismiss();
            });
        }
    }
}
