package com.fileguard.app.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.fileguard.app.R;
import com.fileguard.app.models.DuplicateGroup;
import com.fileguard.app.models.FileItem;
import com.fileguard.app.storage.StorageStatsHelper;

import java.util.ArrayList;
import java.util.List;

/**
 * RecyclerView Adapter rendering duplicate group cards with group statistics,
 * method badges, nested file lists, selection controls, item click listeners, and batch deletion callbacks.
 */
public class DuplicateGroupAdapter extends RecyclerView.Adapter<DuplicateGroupAdapter.GroupViewHolder> {

    public interface GroupActionListener {
        void onDeleteSelected(DuplicateGroup group, List<FileItem> selectedFiles);
        void onItemClick(FileItem item);
    }

    private final List<DuplicateGroup> groups = new ArrayList<>();
    private final GroupActionListener listener;

    public DuplicateGroupAdapter(GroupActionListener listener) {
        this.listener = listener;
    }

    public void setGroups(List<DuplicateGroup> newGroups) {
        groups.clear();
        if (newGroups != null) {
            groups.addAll(newGroups);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public GroupViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_duplicate_group, parent, false);
        return new GroupViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull GroupViewHolder holder, int position) {
        DuplicateGroup group = groups.get(position);
        holder.bind(group, position + 1, listener);
    }

    @Override
    public int getItemCount() {
        return groups.size();
    }

    public static class GroupViewHolder extends RecyclerView.ViewHolder {

        private final TextView tvTitle;
        private final TextView tvBadge;
        private final TextView tvSavings;
        private final LinearLayout containerFiles;
        private final Button btnSelectExtra;
        private final Button btnDeleteSelected;

        public GroupViewHolder(@NonNull View itemView) {
            super(itemView);
            tvTitle = itemView.findViewById(R.id.tv_group_title);
            tvBadge = itemView.findViewById(R.id.tv_group_badge);
            tvSavings = itemView.findViewById(R.id.tv_group_savings);
            containerFiles = itemView.findViewById(R.id.container_group_files);
            btnSelectExtra = itemView.findViewById(R.id.btn_select_all_group);
            btnDeleteSelected = itemView.findViewById(R.id.btn_delete_group_selected);
        }

        public void bind(DuplicateGroup group, int groupNumber, GroupActionListener listener) {
            if (group == null) return;

            tvTitle.setText(group.getGroupType() + " Group #" + groupNumber);
            tvBadge.setText(group.getComparisonMethod() + " (" + (int) group.getSimilarityScore() + "%)");
            tvSavings.setText("Reclaimable: " + StorageStatsHelper.formatBytes(group.getReclaimableBytes()));

            containerFiles.removeAllViews();
            List<FileItem> fileList = group.getFiles();

            for (int i = 0; i < fileList.size(); i++) {
                FileItem file = fileList.get(i);
                View rowView = LayoutInflater.from(itemView.getContext()).inflate(R.layout.item_duplicate_file, containerFiles, false);

                CheckBox cb = rowView.findViewById(R.id.cb_dup_file_select);
                ImageView ivIcon = rowView.findViewById(R.id.iv_dup_file_icon);
                TextView tvName = rowView.findViewById(R.id.tv_dup_file_name);
                TextView tvMeta = rowView.findViewById(R.id.tv_dup_file_meta);

                if (tvName != null) tvName.setText(file.getName());
                if (tvMeta != null) {
                    String role = (i == 0) ? "[Original Candidate]" : "[Copy]";
                    String score = "EXACT".equals(group.getGroupType()) ? "" : " • Match: " + String.format("%.1f%%", file.getSimilarityScore());
                    tvMeta.setText(file.getFormattedSize() + " • " + role + score);
                }

                if (ivIcon != null && file.getMimeType() != null && file.getMimeType().startsWith("image/")) {
                    try {
                        ivIcon.setImageURI(file.getUri());
                    } catch (Exception ignored) {
                        ivIcon.setImageResource(R.drawable.ic_files);
                    }
                }

                if (cb != null) {
                    cb.setChecked(file.isSelected());
                    cb.setOnCheckedChangeListener((buttonView, isChecked) -> file.setSelected(isChecked));
                }

                rowView.setOnClickListener(v -> {
                    if (listener != null) listener.onItemClick(file);
                });

                containerFiles.addView(rowView);
            }

            if (btnSelectExtra != null) {
                btnSelectExtra.setOnClickListener(v -> {
                    for (int i = 0; i < fileList.size(); i++) {
                        fileList.get(i).setSelected(i > 0);
                    }
                    bind(group, groupNumber, listener);
                });
            }

            if (btnDeleteSelected != null) {
                btnDeleteSelected.setOnClickListener(v -> {
                    List<FileItem> selected = new ArrayList<>();
                    for (FileItem f : fileList) {
                        if (f.isSelected()) selected.add(f);
                    }
                    if (listener != null) listener.onDeleteSelected(group, selected);
                });
            }
        }
    }
}
