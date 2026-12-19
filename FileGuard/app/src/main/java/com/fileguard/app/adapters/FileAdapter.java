package com.fileguard.app.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.fileguard.app.R;
import com.fileguard.app.models.FileItem;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.checkbox.MaterialCheckBox;

import java.util.ArrayList;
import java.util.List;

/**
 * RecyclerView Adapter supporting List and Grid view modes, file type icon assignment,
 * item selection state toggle, and file operation callbacks.
 */
public class FileAdapter extends RecyclerView.Adapter<FileAdapter.FileViewHolder> {

    public interface FileItemListener {
        void onItemClick(FileItem item);
        void onItemLongClick(FileItem item);
        void onMoreClick(FileItem item, View anchorView);
    }

    private static final int VIEW_TYPE_LIST = 1;
    private static final int VIEW_TYPE_GRID = 2;

    private final List<FileItem> items = new ArrayList<>();
    private final FileItemListener listener;
    private boolean isGridView = false;
    private boolean isMultiSelectMode = false;

    public FileAdapter(FileItemListener listener) {
        this.listener = listener;
    }

    public void setItems(List<FileItem> newItems) {
        items.clear();
        if (newItems != null) {
            items.addAll(newItems);
        }
        notifyDataSetChanged();
    }

    public void setGridView(boolean gridView) {
        if (this.isGridView != gridView) {
            this.isGridView = gridView;
            notifyDataSetChanged();
        }
    }

    public void setMultiSelectMode(boolean multiSelectMode) {
        this.isMultiSelectMode = multiSelectMode;
        notifyDataSetChanged();
    }

    @Override
    public int getItemViewType(int position) {
        return isGridView ? VIEW_TYPE_GRID : VIEW_TYPE_LIST;
    }

    @NonNull
    @Override
    public FileViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        int layoutId = (viewType == VIEW_TYPE_GRID) ? R.layout.item_file_grid : R.layout.item_file_list;
        View view = LayoutInflater.from(parent.getContext()).inflate(layoutId, parent, false);
        return new FileViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull FileViewHolder holder, int position) {
        FileItem item = items.get(position);
        holder.bind(item, isMultiSelectMode, listener);
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    public static class FileViewHolder extends RecyclerView.ViewHolder {

        private final MaterialCardView cardView;
        private final ImageView ivIcon;
        private final TextView tvName;
        private final TextView tvDetails;
        private final MaterialCheckBox cbSelect;
        private final ImageButton btnMore;

        public FileViewHolder(@NonNull View itemView) {
            super(itemView);
            cardView = (MaterialCardView) itemView;
            ivIcon = itemView.findViewById(R.id.iv_file_icon);
            tvName = itemView.findViewById(R.id.tv_file_name);
            tvDetails = itemView.findViewById(R.id.tv_file_details);
            cbSelect = itemView.findViewById(R.id.cb_file_select);
            btnMore = itemView.findViewById(R.id.btn_file_more);
        }

        public void bind(FileItem item, boolean isMultiSelectMode, FileItemListener listener) {
            if (item == null) return;

            tvName.setText(item.getName());
            tvDetails.setText(item.getFormattedSize() + " • " + item.getFormattedLastModified());

            // Assign File Type Icon
            if (item.isDirectory()) {
                ivIcon.setImageResource(R.drawable.ic_folder);
                ivIcon.setColorFilter(ContextCompat.getColor(itemView.getContext(), R.color.accent_primary));
            } else {
                ivIcon.setImageResource(R.drawable.ic_files);
                ivIcon.setColorFilter(ContextCompat.getColor(itemView.getContext(), R.color.accent_secondary));
            }

            // Selection Checkbox State
            if (cbSelect != null) {
                cbSelect.setVisibility(isMultiSelectMode ? View.VISIBLE : View.GONE);
                cbSelect.setChecked(item.isSelected());
            }

            // Highlight selected card background
            if (item.isSelected()) {
                cardView.setStrokeColor(ContextCompat.getColor(itemView.getContext(), R.color.accent_primary));
                cardView.setStrokeWidth(4);
            } else {
                cardView.setStrokeColor(ContextCompat.getColor(itemView.getContext(), R.color.divider));
                cardView.setStrokeWidth(2);
            }

            // Click Callbacks
            itemView.setOnClickListener(v -> {
                if (listener != null) listener.onItemClick(item);
            });

            itemView.setOnLongClickListener(v -> {
                if (listener != null) listener.onItemLongClick(item);
                return true;
            });

            if (btnMore != null) {
                btnMore.setOnClickListener(v -> {
                    if (listener != null) listener.onMoreClick(item, v);
                });
            }
        }
    }
}
