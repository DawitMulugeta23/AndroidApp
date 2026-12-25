package com.fileguard.app.adapters;

import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.fileguard.app.R;
import com.fileguard.app.security.fileencryption.FileEncryptionHistoryItem;
import com.fileguard.app.storage.StorageStatsHelper;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.checkbox.MaterialCheckBox;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * RecyclerView Adapter rendering selectable encrypted or decrypted files
 * with crisp rectangle checkboxes and active border/background highlight.
 */
public class FileEncryptionHistoryAdapter extends RecyclerView.Adapter<FileEncryptionHistoryAdapter.HistoryViewHolder> {

    public interface SelectionListener {
        void onSelectionChanged(List<FileEncryptionHistoryItem> selectedItems);
    }

    private final List<FileEncryptionHistoryItem> historyList = new ArrayList<>();
    private final Set<Long> selectedIds = new LinkedHashSet<>();
    private SelectionListener selectionListener;

    public void setSelectionListener(SelectionListener listener) {
        this.selectionListener = listener;
    }

    public void setHistory(List<FileEncryptionHistoryItem> items) {
        historyList.clear();
        if (items != null) {
            historyList.addAll(items);
        }
        // Drop any selected IDs that are no longer present in the filtered list
        Set<Long> validIds = new LinkedHashSet<>();
        for (FileEncryptionHistoryItem item : historyList) {
            if (item != null && selectedIds.contains(item.getId())) {
                validIds.add(item.getId());
            }
        }
        selectedIds.clear();
        selectedIds.addAll(validIds);
        notifyDataSetChanged();
    }

    public void clearSelection() {
        if (selectedIds.isEmpty()) return;
        selectedIds.clear();
        notifyDataSetChanged();
        if (selectionListener != null) {
            selectionListener.onSelectionChanged(new ArrayList<>());
        }
    }

    public List<FileEncryptionHistoryItem> getSelectedItems() {
        List<FileEncryptionHistoryItem> selected = new ArrayList<>();
        for (FileEncryptionHistoryItem item : historyList) {
            if (item != null && selectedIds.contains(item.getId())) {
                selected.add(item);
            }
        }
        return selected;
    }

    @NonNull
    @Override
    public HistoryViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_file_encryption_history, parent, false);
        return new HistoryViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull HistoryViewHolder holder, int position) {
        FileEncryptionHistoryItem item = historyList.get(position);
        boolean isSelected = item != null && selectedIds.contains(item.getId());
        holder.bind(item, isSelected, clicked -> {
            if (clicked == null) return;
            if (selectedIds.contains(clicked.getId())) {
                selectedIds.remove(clicked.getId());
            } else {
                selectedIds.add(clicked.getId());
            }
            int adapterPos = holder.getBindingAdapterPosition();
            if (adapterPos != RecyclerView.NO_POSITION) {
                notifyItemChanged(adapterPos);
            } else {
                notifyDataSetChanged();
            }
            if (selectionListener != null) {
                selectionListener.onSelectionChanged(getSelectedItems());
            }
        });
    }

    @Override
    public int getItemCount() {
        return historyList.size();
    }

    public static class HistoryViewHolder extends RecyclerView.ViewHolder {

        public interface OnRowClickListener {
            void onClick(FileEncryptionHistoryItem item);
        }

        private final MaterialCardView cardView;
        private final MaterialCheckBox cbSelect;
        private final TextView tvName;
        private final TextView tvType;
        private final TextView tvMeta;
        private final TextView tvStatus;

        public HistoryViewHolder(@NonNull View itemView) {
            super(itemView);
            cardView = (MaterialCardView) itemView;
            cbSelect = itemView.findViewById(R.id.cb_history_select);
            tvName = itemView.findViewById(R.id.tv_enc_history_name);
            tvType = itemView.findViewById(R.id.tv_enc_history_type);
            tvMeta = itemView.findViewById(R.id.tv_enc_history_meta);
            tvStatus = itemView.findViewById(R.id.tv_enc_history_status);
        }

        public void bind(FileEncryptionHistoryItem item, boolean isSelected, OnRowClickListener onClick) {
            if (item == null) return;

            String destName = item.getDestinationDisplayName();
            String srcName = item.getSourceDisplayName();
            boolean hasDest = destName != null && !destName.trim().isEmpty();
            tvName.setText(item.getEffectiveDisplayName());

            String opType = item.getOperationType() != null ? item.getOperationType() : "";
            tvType.setText("ENCRYPT".equalsIgnoreCase(opType) ? "ENCRYPTED" : "DECRYPTED");

            SimpleDateFormat sdf = new SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault());
            String dateStr = sdf.format(new Date(item.getCompletedAt()));
            String sizeStr = StorageStatsHelper.formatBytes(item.getFileSizeBytes());
            String srcPart = (hasDest && srcName != null && !srcName.isEmpty() && !srcName.equals(destName))
                    ? "From: " + srcName + " • "
                    : "";

            tvMeta.setText(srcPart + sizeStr + " • " + dateStr + " • " + item.getEncryptionAlgorithm());

            String destUri = item.getDestinationUri();
            if (destUri != null && !destUri.isEmpty()) {
                tvStatus.setText("Ready • " + ("ENCRYPT".equalsIgnoreCase(opType) ? "Select to decrypt" : "Select to encrypt"));
                tvStatus.setTextColor(ContextCompat.getColor(itemView.getContext(), R.color.accent_secondary));
            } else {
                tvStatus.setText("Path unavailable (use Select File)");
                tvStatus.setTextColor(ContextCompat.getColor(itemView.getContext(), R.color.text_muted));
            }

            // Crisp rectangle checkbox with right-sign checkmark
            int checkedColor = ContextCompat.getColor(itemView.getContext(), R.color.accent_primary);
            int uncheckedColor = ContextCompat.getColor(itemView.getContext(), R.color.text_secondary);
            cbSelect.setButtonTintList(new ColorStateList(
                    new int[][]{
                            new int[]{android.R.attr.state_checked},
                            new int[]{}
                    },
                    new int[]{checkedColor, uncheckedColor}
            ));
            cbSelect.setChecked(isSelected);

            if (isSelected) {
                cardView.setStrokeColor(checkedColor);
                cardView.setStrokeWidth(4);
                cardView.setCardBackgroundColor(ContextCompat.getColor(itemView.getContext(), R.color.accent_primary_soft));
            } else {
                cardView.setStrokeColor(ContextCompat.getColor(itemView.getContext(), R.color.divider));
                cardView.setStrokeWidth(2);
                cardView.setCardBackgroundColor(ContextCompat.getColor(itemView.getContext(), R.color.surface_elevated));
            }

            itemView.setOnClickListener(v -> {
                if (onClick != null) onClick.onClick(item);
            });
        }
    }
}
