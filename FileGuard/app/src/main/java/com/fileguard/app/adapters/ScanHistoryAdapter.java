package com.fileguard.app.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.fileguard.app.R;
import com.fileguard.app.models.ScanHistoryItem;
import com.fileguard.app.storage.StorageStatsHelper;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * RecyclerView Adapter rendering past scan execution history items.
 */
public class ScanHistoryAdapter extends RecyclerView.Adapter<ScanHistoryAdapter.HistoryViewHolder> {

    private final List<ScanHistoryItem> historyList = new ArrayList<>();

    public void setHistory(List<ScanHistoryItem> items) {
        historyList.clear();
        if (items != null) {
            historyList.addAll(items);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public HistoryViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_scan_history, parent, false);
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

        private final TextView tvDate;
        private final TextView tvStatus;
        private final TextView tvDetails;
        private final TextView tvReclaimable;

        public HistoryViewHolder(@NonNull View itemView) {
            super(itemView);
            tvDate = itemView.findViewById(R.id.tv_history_date);
            tvStatus = itemView.findViewById(R.id.tv_history_status);
            tvDetails = itemView.findViewById(R.id.tv_history_details);
            tvReclaimable = itemView.findViewById(R.id.tv_history_reclaimable);
        }

        public void bind(ScanHistoryItem item) {
            if (item == null) return;

            SimpleDateFormat sdf = new SimpleDateFormat("MMM dd, yyyy HH:mm", Locale.getDefault());
            String dateStr = sdf.format(new Date(item.getScanCompletedAt()));

            tvDate.setText(dateStr);
            tvStatus.setText(item.getScanStatus());
            tvDetails.setText("Examined " + item.getFilesExamined() + " files • Exact: " + item.getExactGroupsFound() + " • Similar: " + item.getSimilarGroupsFound());
            tvReclaimable.setText("Reclaimable: " + StorageStatsHelper.formatBytes(item.getReclaimableBytes()));
        }
    }
}
