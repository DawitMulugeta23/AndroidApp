package com.fileguard.app.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.fileguard.app.R;
import com.fileguard.app.vault.VaultFile;
import com.fileguard.app.vault.VaultFolder;

import java.util.ArrayList;
import java.util.List;

/**
 * RecyclerView Adapter rendering protected Private Vault files and folders.
 */
public class VaultFileAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    private static final int TYPE_FOLDER = 1;
    private static final int TYPE_FILE = 2;

    public interface OnItemClickListener {
        void onFolderClick(VaultFolder folder);
        void onFileClick(VaultFile file);
        void onFileMoreClick(VaultFile file, View anchor);
    }

    private final List<Object> items = new ArrayList<>();
    private final OnItemClickListener listener;

    public VaultFileAdapter(OnItemClickListener listener) {
        this.listener = listener;
    }

    public void setData(List<VaultFolder> folders, List<VaultFile> files) {
        items.clear();
        if (folders != null) items.addAll(folders);
        if (files != null) items.addAll(files);
        notifyDataSetChanged();
    }

    @Override
    public int getItemViewType(int position) {
        if (items.get(position) instanceof VaultFolder) {
            return TYPE_FOLDER;
        }
        return TYPE_FILE;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_vault_file, parent, false);
        return new VaultViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        Object item = items.get(position);
        if (holder instanceof VaultViewHolder) {
            ((VaultViewHolder) holder).bind(item, listener);
        }
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    public static class VaultViewHolder extends RecyclerView.ViewHolder {

        private final ImageView ivIcon;
        private final TextView tvName;
        private final TextView tvMeta;
        private final ImageButton btnMore;

        public VaultViewHolder(@NonNull View itemView) {
            super(itemView);
            ivIcon = itemView.findViewById(R.id.iv_vault_file_icon);
            tvName = itemView.findViewById(R.id.tv_vault_file_name);
            tvMeta = itemView.findViewById(R.id.tv_vault_file_meta);
            btnMore = itemView.findViewById(R.id.btn_vault_file_more);
        }

        public void bind(Object item, OnItemClickListener listener) {
            if (item instanceof VaultFolder) {
                VaultFolder folder = (VaultFolder) item;
                ivIcon.setImageResource(R.drawable.ic_folder);
                tvName.setText(folder.getFolderName());
                tvMeta.setText("Folder");
                btnMore.setVisibility(View.GONE);

                itemView.setOnClickListener(v -> {
                    if (listener != null) listener.onFolderClick(folder);
                });

            } else if (item instanceof VaultFile) {
                VaultFile file = (VaultFile) item;
                ivIcon.setImageResource(R.drawable.ic_vault);
                tvName.setText(file.getOriginalDisplayName());
                tvMeta.setText(file.getFormattedSize() + " • AES-256-GCM");
                btnMore.setVisibility(View.VISIBLE);

                itemView.setOnClickListener(v -> {
                    if (listener != null) listener.onFileClick(file);
                });

                btnMore.setOnClickListener(v -> {
                    if (listener != null) listener.onFileMoreClick(file, btnMore);
                });
            }
        }
    }
}
