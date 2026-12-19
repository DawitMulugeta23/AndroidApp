package com.fileguard.app.adapters;

import android.net.Uri;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.fileguard.app.R;
import com.fileguard.app.monitoring.FileChangeEvent;
import com.fileguard.app.storage.StorageStatsHelper;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * RecyclerView Adapter rendering detected filesystem change events.
 */
public class FileChangeEventAdapter extends RecyclerView.Adapter<FileChangeEventAdapter.EventViewHolder> {

    private final List<FileChangeEvent> events = new ArrayList<>();

    public void setEvents(List<FileChangeEvent> newEvents) {
        events.clear();
        if (newEvents != null) events.addAll(newEvents);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public EventViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_file_change_event, parent, false);
        return new EventViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull EventViewHolder holder, int position) {
        holder.bind(events.get(position));
    }

    @Override
    public int getItemCount() {
        return events.size();
    }

    public static class EventViewHolder extends RecyclerView.ViewHolder {

        private final TextView tvFileName;
        private final TextView tvBadge;
        private final TextView tvDetails;

        public EventViewHolder(@NonNull View itemView) {
            super(itemView);
            tvFileName = itemView.findViewById(R.id.tv_event_file_name);
            tvBadge = itemView.findViewById(R.id.tv_event_type_badge);
            tvDetails = itemView.findViewById(R.id.tv_event_details);
        }

        public void bind(FileChangeEvent event) {
            if (event == null) return;

            Uri uri = Uri.parse(event.getFileReference());
            String name = uri.getLastPathSegment() != null ? uri.getLastPathSegment() : event.getFileReference();
            tvFileName.setText(name);
            tvBadge.setText(event.getEventType().getLabel());

            SimpleDateFormat sdf = new SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault());
            String dateStr = sdf.format(new Date(event.getDetectedAt()));
            String sizeStr = StorageStatsHelper.formatBytes(event.getCurrentFileSize());

            tvDetails.setText("Source: " + event.getDetectionSource() + " • Size: " + sizeStr + " • " + dateStr);
        }
    }
}
