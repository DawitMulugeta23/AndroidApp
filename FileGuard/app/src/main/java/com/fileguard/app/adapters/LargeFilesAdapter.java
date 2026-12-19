package com.fileguard.app.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.fileguard.app.R;
import com.fileguard.app.models.FileItem;

import java.util.ArrayList;
import java.util.List;

/**
 * RecyclerView Adapter rendering large file items and deletion actions.
 */
public class LargeFilesAdapter extends RecyclerView.Adapter<LargeFilesAdapter.LargeFileViewHolder> {

    public interface OnLargeFileActionListener {
        void onDeleteFile(FileItem file);
    }

    private final List<FileItem> files = new ArrayList<>();
    private final OnLargeFileActionListener listener;

    public LargeFilesAdapter(OnLargeFileActionListener listener) {
        this.listener = listener;
    }

    public void setFiles(List<FileItem> newFiles) {
        files.clear();
        if (newFiles != null) files.addAll(newFiles);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public LargeFileViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_large_file, parent, false);
        return new LargeFileViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull LargeFileViewHolder holder, int position) {
        holder.bind(files.get(position), listener);
    }

    @Override
    public int getItemCount() {
        return files.size();
    }

    public static class LargeFileViewHolder extends RecyclerView.ViewHolder {

        private final TextView tvFileName;
        private final TextView tvFileMeta;
        private final ImageButton btnDelete;

        public LargeFileViewHolder(@NonNull View itemView) {
            super(itemView);
            tvFileName = itemView.findViewById(R.id.tv_large_file_name);
            tvFileMeta = itemView.findViewById(R.id.tv_large_file_meta);
            btnDelete = itemView.findViewById(R.id.btn_delete_large_file);
        }

        public void bind(FileItem file, OnLargeFileActionListener listener) {
            if (file == null) return;

            tvFileName.setText(file.getName());
            tvFileMeta.setText(file.getFormattedSize() + " • " + file.getFormattedLastModified());

            btnDelete.setOnClickListener(v -> {
                if (listener != null) listener.onDeleteFile(file);
            });
        }
    }
}
