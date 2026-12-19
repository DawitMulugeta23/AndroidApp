package com.fileguard.app.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.fileguard.app.R;
import com.fileguard.app.security.fileencryption.FileEncryptionHistoryItem;
import com.fileguard.app.storage.StorageStatsHelper;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * RecyclerView Adapter rendering file encryption and decryption operation history entries.
 */
public class FileEncryptionHistoryAdapter extends RecyclerView.Adapter<FileEncryptionHistoryAdapter.HistoryViewHolder> {

    private final List<FileEncryptionHistoryItem> historyList = new ArrayList<>();

    public void setHistory(List<FileEncryptionHistoryItem> items) {
        historyList.clear();
        if (items != null) {
            historyList.addAll(items);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public HistoryViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_file_encryption_history, parent, false);
        return new HistoryViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull HistoryViewHolder holder, int position) {
        holder.bind(historyList.get(position));
    }

    @Override
    public int getItemCount() {
        return historyList.size();
    }

    public static class HistoryViewHolder extends RecyclerView.ViewHolder {

        private final TextView tvName;
        private final TextView tvType;
        private final TextView tvMeta;
        private final TextView tvStatus;

        public HistoryViewHolder(@NonNull View itemView) {
            super(itemView);
            tvName = itemView.findViewById(R.id.tv_enc_history_name);
            tvType = itemView.findViewById(R.id.tv_enc_history_type);
            tvMeta = itemView.findViewById(R.id.tv_enc_history_meta);
            tvStatus = itemView.findViewById(R.id.tv_enc_history_status);
        }

        public void bind(FileEncryptionHistoryItem item) {
            if (item == null) return;

            tvName.setText(item.getSourceDisplayName());
            tvType.setText(item.getOperationType());

            SimpleDateFormat sdf = new SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault());
            String dateStr = sdf.format(new Date(item.getCompletedAt()));
            String sizeStr = StorageStatsHelper.formatBytes(item.getFileSizeBytes());

            tvMeta.setText(sizeStr + " • " + dateStr + " • " + item.getEncryptionAlgorithm());
            tvStatus.setText("Status: " + item.getOperationStatus() + (item.getErrorCode().isEmpty() ? "" : " (" + item.getErrorCode() + ")"));
        }
    }
}
