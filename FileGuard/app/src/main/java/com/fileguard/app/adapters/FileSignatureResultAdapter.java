package com.fileguard.app.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.fileguard.app.R;
import com.fileguard.app.models.SignatureMatchStatus;
import com.fileguard.app.services.FileSignatureDetector;

import java.util.ArrayList;
import java.util.List;

/**
 * RecyclerView Adapter rendering binary magic bytes file signature detection results and mismatch warnings.
 */
public class FileSignatureResultAdapter extends RecyclerView.Adapter<FileSignatureResultAdapter.SignatureViewHolder> {

    private final List<FileSignatureDetector.FileTypeDetectionResult> results = new ArrayList<>();

    public void setResults(List<FileSignatureDetector.FileTypeDetectionResult> newResults) {
        results.clear();
        if (newResults != null) results.addAll(newResults);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public SignatureViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_file_signature_result, parent, false);
        return new SignatureViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull SignatureViewHolder holder, int position) {
        holder.bind(results.get(position));
    }

    @Override
    public int getItemCount() {
        return results.size();
    }

    public static class SignatureViewHolder extends RecyclerView.ViewHolder {

        private final TextView tvFileName;
        private final TextView tvBadge;
        private final TextView tvFormat;
        private final TextView tvDetails;

        public SignatureViewHolder(@NonNull View itemView) {
            super(itemView);
            tvFileName = itemView.findViewById(R.id.tv_sig_file_name);
            tvBadge = itemView.findViewById(R.id.tv_sig_status_badge);
            tvFormat = itemView.findViewById(R.id.tv_sig_detected_format);
            tvDetails = itemView.findViewById(R.id.tv_sig_details);
        }

        public void bind(FileSignatureDetector.FileTypeDetectionResult result) {
            if (result == null) return;

            String name = result.getFileUri() != null && result.getFileUri().getLastPathSegment() != null ?
                    result.getFileUri().getLastPathSegment() : "File";
            tvFileName.setText(name);

            SignatureMatchStatus status = result.getMatchStatus();
            tvBadge.setText(status.getLabel());

            if (status == SignatureMatchStatus.EXTENSION_MISMATCH) {
                tvBadge.setTextColor(ContextCompat.getColor(itemView.getContext(), R.color.status_error));
                tvDetails.setTextColor(ContextCompat.getColor(itemView.getContext(), R.color.status_error));
            } else if (status == SignatureMatchStatus.MATCH) {
                tvBadge.setTextColor(ContextCompat.getColor(itemView.getContext(), R.color.status_success));
                tvDetails.setTextColor(ContextCompat.getColor(itemView.getContext(), R.color.text_secondary));
            } else {
                tvBadge.setTextColor(ContextCompat.getColor(itemView.getContext(), R.color.accent_secondary));
                tvDetails.setTextColor(ContextCompat.getColor(itemView.getContext(), R.color.text_secondary));
            }

            tvFormat.setText("Detected: " + result.getDetectedFormat() + " (Magic: " + result.getSignatureHex() + ")");
            tvDetails.setText(result.getMismatchDetails());
        }
    }
}
