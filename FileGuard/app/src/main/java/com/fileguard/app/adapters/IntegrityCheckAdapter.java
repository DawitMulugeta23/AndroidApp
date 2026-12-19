package com.fileguard.app.adapters;

import android.net.Uri;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.fileguard.app.R;
import com.fileguard.app.integrity.FileIntegrityBaseline;
import com.fileguard.app.integrity.FileIntegrityCheck;
import com.fileguard.app.models.IntegrityStatus;

import java.util.ArrayList;
import java.util.List;

/**
 * RecyclerView Adapter rendering file integrity check status items and baseline management actions.
 */
public class IntegrityCheckAdapter extends RecyclerView.Adapter<IntegrityCheckAdapter.CheckViewHolder> {

    public interface OnApproveBaselineListener {
        void onApprove(FileIntegrityBaseline baseline, String newSha256, long newSize);
    }

    private final List<FileIntegrityBaseline> baselines = new ArrayList<>();
    private final List<FileIntegrityCheck> checks = new ArrayList<>();
    private final OnApproveBaselineListener approveListener;

    public IntegrityCheckAdapter(OnApproveBaselineListener approveListener) {
        this.approveListener = approveListener;
    }

    public void setData(List<FileIntegrityBaseline> newBaselines, List<FileIntegrityCheck> newChecks) {
        baselines.clear();
        checks.clear();
        if (newBaselines != null) baselines.addAll(newBaselines);
        if (newChecks != null) checks.addAll(newChecks);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public CheckViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_integrity_check, parent, false);
        return new CheckViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull CheckViewHolder holder, int position) {
        FileIntegrityBaseline baseline = baselines.get(position);
        FileIntegrityCheck matchingCheck = null;
        for (FileIntegrityCheck check : checks) {
            if (check.getFileReference().equals(baseline.getFileReference())) {
                matchingCheck = check;
                break;
            }
        }
        holder.bind(baseline, matchingCheck, approveListener);
    }

    @Override
    public int getItemCount() {
        return baselines.size();
    }

    public static class CheckViewHolder extends RecyclerView.ViewHolder {

        private final TextView tvFileName;
        private final TextView tvBadge;
        private final TextView tvExpectedSha;
        private final TextView tvObservedSha;
        private final Button btnApprove;

        public CheckViewHolder(@NonNull View itemView) {
            super(itemView);
            tvFileName = itemView.findViewById(R.id.tv_check_file_name);
            tvBadge = itemView.findViewById(R.id.tv_check_status_badge);
            tvExpectedSha = itemView.findViewById(R.id.tv_check_expected_sha);
            tvObservedSha = itemView.findViewById(R.id.tv_check_observed_sha);
            btnApprove = itemView.findViewById(R.id.btn_approve_new_baseline);
        }

        public void bind(FileIntegrityBaseline baseline, FileIntegrityCheck check, OnApproveBaselineListener listener) {
            if (baseline == null) return;

            Uri uri = Uri.parse(baseline.getFileReference());
            String name = uri.getLastPathSegment() != null ? uri.getLastPathSegment() : baseline.getLogicalIdentifier();
            tvFileName.setText(name);

            tvExpectedSha.setText("Expected SHA-256: " + baseline.getExpectedSha256());

            IntegrityStatus status = check != null ? check.getVerificationStatus() : IntegrityStatus.NOT_TRACKED;
            tvBadge.setText(status.getLabel());

            if (check != null && !check.getObservedSha256().isEmpty()) {
                tvObservedSha.setText("Observed SHA-256: " + check.getObservedSha256());
                tvObservedSha.setVisibility(View.VISIBLE);
            } else {
                tvObservedSha.setVisibility(View.GONE);
            }

            // If digest MISMATCH (MODIFIED), allow user to approve establishing a new baseline!
            if (status == IntegrityStatus.MODIFIED && check != null) {
                btnApprove.setVisibility(View.VISIBLE);
                btnApprove.setOnClickListener(v -> {
                    if (listener != null) listener.onApprove(baseline, check.getObservedSha256(), check.getObservedFileSize());
                });
            } else {
                btnApprove.setVisibility(View.GONE);
            }
        }
    }
}
