package com.fileguard.app.fragments;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.fileguard.app.R;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

/**
 * BottomSheetDialogFragment for advanced search multi-filter options.
 */
public class SearchFilterBottomSheet extends BottomSheetDialogFragment {

    public interface FilterApplyListener {
        void onApply(String extension, String mimeType);
        void onReset();
    }

    private FilterApplyListener listener;

    public void setListener(FilterApplyListener listener) {
        this.listener = listener;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.bottom_sheet_search_filters, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        EditText etExtension = view.findViewById(R.id.et_filter_extension);
        EditText etMime = view.findViewById(R.id.et_filter_mime);
        Button btnApply = view.findViewById(R.id.btn_apply_filters);
        Button btnReset = view.findViewById(R.id.btn_reset_filters);

        if (btnApply != null) {
            btnApply.setOnClickListener(v -> {
                if (listener != null) {
                    String ext = etExtension != null ? etExtension.getText().toString() : "";
                    String mime = etMime != null ? etMime.getText().toString() : "";
                    listener.onApply(ext, mime);
                }
                dismiss();
            });
        }

        if (btnReset != null) {
            btnReset.setOnClickListener(v -> {
                if (listener != null) {
                    listener.onReset();
                }
                dismiss();
            });
        }
    }
}
