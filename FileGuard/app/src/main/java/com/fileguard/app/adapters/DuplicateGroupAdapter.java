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
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.fileguard.app.R;
import com.fileguard.app.models.DuplicateGroup;
import com.fileguard.app.models.FileItem;
import com.fileguard.app.storage.StorageStatsHelper;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * RecyclerView Adapter rendering expandable duplicate group cards with full file metadata
 * (name, path, size, type, last modified), classification badge, real similarity scores,
 * safe multi-selection, compare action, and Recycle Bin removal callback.
 */
public class DuplicateGroupAdapter extends RecyclerView.Adapter<DuplicateGroupAdapter.GroupViewHolder> {

    public interface GroupActionListener {
        void onDeleteSelected(DuplicateGroup group, List<FileItem> selectedFiles);
        void onCompareGroup(DuplicateGroup group);
        void onItemClick(FileItem item);
    }

    private final List<DuplicateGroup> groups = new ArrayList<>();
    private final Set<Long> collapsedGroupIds = new HashSet<>();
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
        boolean collapsed = collapsedGroupIds.contains(group.getId());
        holder.bind(group, position + 1, collapsed, () -> {
            if (collapsedGroupIds.contains(group.getId())) {
                collapsedGroupIds.remove(group.getId());
            } else {
                collapsedGroupIds.add(group.getId());
            }
            int adapterPos = holder.getBindingAdapterPosition();
            if (adapterPos != RecyclerView.NO_POSITION) {
                notifyItemChanged(adapterPos);
            }
        }, () -> {
            int adapterPos = holder.getBindingAdapterPosition();
            if (adapterPos != RecyclerView.NO_POSITION) {
                notifyItemChanged(adapterPos);
            }
        }, listener);
    }

    @Override
    public int getItemCount() {
        return groups.size();
    }

    public static class GroupViewHolder extends RecyclerView.ViewHolder {

        private final View layoutHeader;
        private final View layoutBody;
        private final ImageView ivExpand;
        private final TextView tvTitle;
        private final TextView tvBadge;
        private final TextView tvSavings;
        private final LinearLayout containerFiles;
        private final Button btnCompare;
        private final Button btnSelectExtra;
        private final Button btnDeleteSelected;

        public GroupViewHolder(@NonNull View itemView) {
            super(itemView);
            layoutHeader = itemView.findViewById(R.id.layout_group_header);
            layoutBody = itemView.findViewById(R.id.layout_group_body);
            ivExpand = itemView.findViewById(R.id.iv_group_expand);
            tvTitle = itemView.findViewById(R.id.tv_group_title);
            tvBadge = itemView.findViewById(R.id.tv_group_badge);
            tvSavings = itemView.findViewById(R.id.tv_group_savings);
            containerFiles = itemView.findViewById(R.id.container_group_files);
            btnCompare = itemView.findViewById(R.id.btn_compare_group);
            btnSelectExtra = itemView.findViewById(R.id.btn_select_all_group);
            btnDeleteSelected = itemView.findViewById(R.id.btn_delete_group_selected);
        }

        public void bind(DuplicateGroup group, int groupNumber, boolean collapsed,
                         Runnable onToggleCollapse, Runnable onRefreshRow, GroupActionListener listener) {
            if (group == null) return;

            boolean isExact = "EXACT".equalsIgnoreCase(group.getGroupType());
            tvTitle.setText((isExact ? "Exact" : "Similar") + " Group #" + groupNumber + " (" + group.getFiles().size() + " files)");
            if (isExact) {
                tvBadge.setText(group.getComparisonMethod() + " • 100%");
                tvBadge.setTextColor(ContextCompat.getColor(itemView.getContext(), R.color.accent_primary));
            } else {
                tvBadge.setText(group.getComparisonMethod() + " • " + String.format(Locale.getDefault(), "%.1f%%", group.getSimilarityScore()));
                tvBadge.setTextColor(ContextCompat.getColor(itemView.getContext(), R.color.accent_secondary));
            }
            tvSavings.setText("Potential savings: " + StorageStatsHelper.formatBytes(group.getReclaimableBytes()));

            if (layoutBody != null) {
                layoutBody.setVisibility(collapsed ? View.GONE : View.VISIBLE);
            }
            if (ivExpand != null) {
                ivExpand.setRotation(collapsed ? 90f : 270f);
            }
            if (layoutHeader != null) {
                layoutHeader.setOnClickListener(v -> {
                    if (onToggleCollapse != null) onToggleCollapse.run();
                });
            }

            containerFiles.removeAllViews();
            List<FileItem> fileList = group.getFiles();
            if (!collapsed) {
                for (int i = 0; i < fileList.size(); i++) {
                    FileItem file = fileList.get(i);
                    View rowView = LayoutInflater.from(itemView.getContext()).inflate(R.layout.item_duplicate_file, containerFiles, false);

                    CheckBox cb = rowView.findViewById(R.id.cb_dup_file_select);
                    ImageView ivIcon = rowView.findViewById(R.id.iv_dup_file_icon);
                    TextView tvName = rowView.findViewById(R.id.tv_dup_file_name);
                    TextView tvPath = rowView.findViewById(R.id.tv_dup_file_path);
                    TextView tvMeta = rowView.findViewById(R.id.tv_dup_file_meta);

                    if (tvName != null) tvName.setText(file.getName());
                    if (tvPath != null) {
                        String displayPath = file.getPath() != null && !file.getPath().isEmpty()
                                ? file.getPath()
                                : (file.getUri() != null ? file.getUri().toString() : "Unknown location");
                        tvPath.setText(displayPath);
                    }
                    if (tvMeta != null) {
                        String role = (i == 0) ? "Candidate keeper (verify)" : "Duplicate copy";
                        String type = file.getMimeType() != null && !file.getMimeType().isEmpty()
                                ? file.getMimeType()
                                : file.getExtension().toUpperCase(Locale.ROOT);
                        String mod = file.getFormattedLastModified();
                        String sim = isExact ? "" : " • " + String.format(Locale.getDefault(), "%.1f%%", file.getSimilarityScore());
                        String avail = file.isUnavailable() ? " • Unavailable" : "";
                        tvMeta.setText(file.getFormattedSize() + " • " + type + " • " + mod + " • " + role + sim + avail);
                        tvMeta.setTextColor(ContextCompat.getColor(itemView.getContext(),
                                file.isUnavailable() ? R.color.status_warning : R.color.text_secondary));
                    }
                    rowView.setAlpha(file.isUnavailable() ? 0.72f : 1.0f);

                    if (ivIcon != null) {
                        String mime = file.getMimeType() != null ? file.getMimeType().toLowerCase(Locale.ROOT) : "";
                        ivIcon.setImageResource(R.drawable.ic_files);
                        if (mime.startsWith("image/")) {
                            ivIcon.setColorFilter(ContextCompat.getColor(itemView.getContext(), R.color.accent_primary));
                        } else if (mime.startsWith("video/") || mime.startsWith("audio/")) {
                            ivIcon.setColorFilter(ContextCompat.getColor(itemView.getContext(), R.color.accent_secondary));
                        } else {
                            ivIcon.setColorFilter(ContextCompat.getColor(itemView.getContext(), R.color.text_secondary));
                        }
                    }

                    if (cb != null) {
                        cb.setOnCheckedChangeListener(null);
                        cb.setChecked(file.isSelected());
                        cb.setOnCheckedChangeListener((buttonView, isChecked) -> file.setSelected(isChecked));
                    }

                    rowView.setOnClickListener(v -> {
                        if (listener != null) listener.onItemClick(file);
                    });

                    containerFiles.addView(rowView);
                }
            }

            if (btnCompare != null) {
                btnCompare.setOnClickListener(v -> {
                    if (listener != null) listener.onCompareGroup(group);
                });
            }

            if (btnSelectExtra != null) {
                btnSelectExtra.setOnClickListener(v -> {
                    for (int i = 0; i < fileList.size(); i++) {
                        fileList.get(i).setSelected(i > 0);
                    }
                    if (onRefreshRow != null) onRefreshRow.run();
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
