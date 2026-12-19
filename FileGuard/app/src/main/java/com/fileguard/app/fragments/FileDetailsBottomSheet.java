package com.fileguard.app.fragments;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.fileguard.app.R;
import com.fileguard.app.models.FileItem;
import com.fileguard.app.models.FileMetadata;
import com.fileguard.app.services.FileOperationService;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

/**
 * Reusable metadata inspector bottom sheet displaying file size, MIME type,
 * URI authority, last modified timestamp, and image dimensions where available.
 */
public class FileDetailsBottomSheet extends BottomSheetDialogFragment {

    private FileItem fileItem;

    public static FileDetailsBottomSheet newInstance(FileItem item) {
        FileDetailsBottomSheet fragment = new FileDetailsBottomSheet();
        fragment.fileItem = item;
        return fragment;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.bottom_sheet_file_details, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        if (fileItem == null || getContext() == null) return;

        FileMetadata metadata = FileOperationService.inspectMetadata(getContext(), fileItem);
        if (metadata == null) return;

        TextView tvName = view.findViewById(R.id.tv_details_name);
        TextView tvLocation = view.findViewById(R.id.tv_meta_location);
        TextView tvSize = view.findViewById(R.id.tv_meta_size);
        TextView tvMime = view.findViewById(R.id.tv_meta_mime);
        TextView tvModified = view.findViewById(R.id.tv_meta_modified);
        TextView tvDimensions = view.findViewById(R.id.tv_meta_dimensions);
        TextView tvProvider = view.findViewById(R.id.tv_meta_provider);

        if (tvName != null) tvName.setText(metadata.getFileName());
        if (tvLocation != null) tvLocation.setText(metadata.getFormattedLocation());
        if (tvSize != null) tvSize.setText(metadata.getFormattedSize());
        if (tvMime != null) tvMime.setText(metadata.getMimeType());
        if (tvModified != null) tvModified.setText(metadata.getFormattedLastModified());
        if (tvProvider != null) tvProvider.setText(metadata.getProviderName());

        if (tvDimensions != null) {
            if (metadata.getImageWidth() > 0 && metadata.getImageHeight() > 0) {
                tvDimensions.setText(metadata.getImageWidth() + " x " + metadata.getImageHeight() + " px");
            } else {
                tvDimensions.setText("N/A");
            }
        }
    }
}
