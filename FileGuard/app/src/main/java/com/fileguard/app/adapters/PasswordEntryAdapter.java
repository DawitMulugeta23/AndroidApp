package com.fileguard.app.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.fileguard.app.R;
import com.fileguard.app.models.PasswordEntry;

import java.util.ArrayList;
import java.util.List;

/**
 * RecyclerView Adapter rendering saved credential entry cards in Password House.
 */
public class PasswordEntryAdapter extends RecyclerView.Adapter<PasswordEntryAdapter.EntryViewHolder> {

    public interface OnEntryClickListener {
        void onEntryClick(PasswordEntry entry);
    }

    private final List<PasswordEntry> entries = new ArrayList<>();
    private final OnEntryClickListener listener;

    public PasswordEntryAdapter(OnEntryClickListener listener) {
        this.listener = listener;
    }

    public void setEntries(List<PasswordEntry> newEntries) {
        entries.clear();
        if (newEntries != null) {
            entries.addAll(newEntries);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public EntryViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_password_entry, parent, false);
        return new EntryViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull EntryViewHolder holder, int position) {
        PasswordEntry entry = entries.get(position);
        holder.bind(entry, listener);
    }

    @Override
    public int getItemCount() {
        return entries.size();
    }

    public static class EntryViewHolder extends RecyclerView.ViewHolder {

        private final TextView tvTitle;
        private final TextView tvSubtitle;
        private final TextView tvCategory;

        public EntryViewHolder(@NonNull View itemView) {
            super(itemView);
            tvTitle = itemView.findViewById(R.id.tv_entry_title);
            tvSubtitle = itemView.findViewById(R.id.tv_entry_subtitle);
            tvCategory = itemView.findViewById(R.id.tv_entry_category);
        }

        public void bind(PasswordEntry entry, OnEntryClickListener listener) {
            if (entry == null) return;

            tvTitle.setText(entry.getTitle());
            tvSubtitle.setText(entry.getUsername() != null && !entry.getUsername().isEmpty() ? entry.getUsername() : "Encrypted Credential");
            tvCategory.setText(entry.getCategory() != null ? entry.getCategory() : "General");

            itemView.setOnClickListener(v -> {
                if (listener != null) listener.onEntryClick(entry);
            });
        }
    }
}
