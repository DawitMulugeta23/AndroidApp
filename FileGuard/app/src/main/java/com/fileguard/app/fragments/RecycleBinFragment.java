package com.fileguard.app.fragments;

import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.fileguard.app.R;
import com.fileguard.app.database.DatabaseContract;
import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.recyclebin.RecycleBinService;
import com.fileguard.app.recyclebin.RecycleBinService.RecycleCategory;
import com.fileguard.app.recyclebin.RecycleBinService.RecycleTarget;
import com.fileguard.app.restore.FileRestoreService;
import com.fileguard.app.storage.StorageStatsHelper;
import com.fileguard.app.utils.AppLogger;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Smart Recycle Bin fragment supporting category filtering (All, Folders, Images, Videos,
 * Documents, Audio), restoration, single-item permanent deletion, and confirmed batch
 * permanent deletion per category. All disk and SQLite work runs off the main thread.
 */
public class RecycleBinFragment extends BaseFragment {

    private static final String TAG = "RecycleBinFragment";

    private RecyclerView rvRecycleList;
    private View layoutEmpty;
    private TextView tvEmptyTitle;
    private TextView tvEmptySubtitle;
    private TextView tvSummary;
    private MaterialButton btnRemoveCategory;
    private ChipGroup chipGroupCategories;
    private RecycleBinAdapter adapter;

    private final List<RecycleItem> allItems = new ArrayList<>();
    private final List<RecycleItem> filteredItems = new ArrayList<>();
    private RecycleCategory activeCategory = RecycleCategory.ALL;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private ActivityResultLauncher<Intent> restoreDestFolderLauncher;
    private RecycleItem pendingRestoreItem;

    public static class RecycleItem {
        private final long id;
        private final String originalRef;
        private final String recoverableRef;
        private final String filename;
        private final long fileSize;
        private final long deletedAt;
        private final RecycleCategory category;

        public RecycleItem(long id, String originalRef, String recoverableRef,
                           String filename, long fileSize, long deletedAt, RecycleCategory category) {
            this.id = id;
            this.originalRef = originalRef;
            this.recoverableRef = recoverableRef;
            this.filename = filename;
            this.fileSize = fileSize;
            this.deletedAt = deletedAt;
            this.category = category != null ? category : RecycleCategory.OTHER;
        }

        public long getId() { return id; }
        public String getOriginalRef() { return originalRef; }
        public String getRecoverableRef() { return recoverableRef; }
        public String getFilename() { return filename; }
        public long getFileSize() { return fileSize; }
        public long getDeletedAt() { return deletedAt; }
        public RecycleCategory getCategory() { return category; }
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_recycle_bin, container, false);
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        restoreDestFolderLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                        Uri destFolder = result.getData().getData();
                        if (destFolder != null && pendingRestoreItem != null) {
                            executeRestore(pendingRestoreItem, destFolder);
                        }
                    }
                }
        );
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        MaterialToolbar toolbar = view.findViewById(R.id.recycle_toolbar);
        if (toolbar != null) {
            toolbar.setTitle(R.string.tool_recycle_bin);
            toolbar.setNavigationIcon(R.drawable.ic_recycle_bin);
        }

        rvRecycleList = view.findViewById(R.id.rv_recycle_items);
        layoutEmpty = view.findViewById(R.id.layout_empty_recycle);
        tvEmptyTitle = view.findViewById(R.id.tv_empty_title);
        tvEmptySubtitle = view.findViewById(R.id.tv_empty_subtitle);
        tvSummary = view.findViewById(R.id.tv_recycle_summary);
        btnRemoveCategory = view.findViewById(R.id.btn_remove_category);
        chipGroupCategories = view.findViewById(R.id.chip_group_recycle_categories);

        adapter = new RecycleBinAdapter(new RecycleBinAdapter.RecycleListener() {
            @Override
            public void onRestore(RecycleItem item) {
                if (item.getCategory() == RecycleCategory.FOLDERS) {
                    executeFolderRestore(item);
                    return;
                }
                pendingRestoreItem = item;
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
                restoreDestFolderLauncher.launch(intent);
            }

            @Override
            public void onDelete(RecycleItem item) {
                confirmPermanentDeleteSingle(item);
            }
        });

        if (rvRecycleList != null) {
            rvRecycleList.setLayoutManager(new LinearLayoutManager(requireContext()));
            rvRecycleList.setAdapter(adapter);
        }

        if (chipGroupCategories != null) {
            chipGroupCategories.setOnCheckedStateChangeListener((group, checkedIds) -> {
                if (checkedIds == null || checkedIds.isEmpty()) {
                    activeCategory = RecycleCategory.ALL;
                } else {
                    activeCategory = categoryForChipId(checkedIds.get(0));
                }
                applyCategoryFilter();
            });
        }

        if (btnRemoveCategory != null) {
            btnRemoveCategory.setOnClickListener(v -> confirmPermanentDeleteCategory());
        }

        loadRecycleBinItems();
    }

    private RecycleCategory categoryForChipId(int chipId) {
        if (chipId == R.id.chip_recycle_folders) return RecycleCategory.FOLDERS;
        if (chipId == R.id.chip_recycle_images) return RecycleCategory.IMAGES;
        if (chipId == R.id.chip_recycle_videos) return RecycleCategory.VIDEOS;
        if (chipId == R.id.chip_recycle_documents) return RecycleCategory.DOCUMENTS;
        if (chipId == R.id.chip_recycle_audio) return RecycleCategory.AUDIO;
        if (chipId == R.id.chip_recycle_encrypted) return RecycleCategory.ENCRYPTED;
        return RecycleCategory.ALL;
    }

    private String removeButtonLabel(RecycleCategory category) {
        switch (category) {
            case FOLDERS: return getString(R.string.recycle_remove_folders);
            case IMAGES: return getString(R.string.recycle_remove_images);
            case VIDEOS: return getString(R.string.recycle_remove_videos);
            case DOCUMENTS: return getString(R.string.recycle_remove_documents);
            case AUDIO: return getString(R.string.recycle_remove_audio);
            default: return getString(R.string.recycle_remove_all);
        }
    }

    private String categoryDisplayName(RecycleCategory category) {
        switch (category) {
            case FOLDERS: return getString(R.string.recycle_cat_folders);
            case IMAGES: return getString(R.string.recycle_cat_images);
            case VIDEOS: return getString(R.string.recycle_cat_videos);
            case DOCUMENTS: return getString(R.string.recycle_cat_documents);
            case AUDIO: return getString(R.string.recycle_cat_audio);
            default: return getString(R.string.filter_all);
        }
    }

    private void loadRecycleBinItems() {
        final android.content.Context appCtx = requireContext().getApplicationContext();
        executor.execute(() -> {
            List<RecycleItem> loaded = new ArrayList<>();
            try {
                SQLiteDatabase db = DatabaseHelper.getInstance(appCtx).getReadableDatabase();
                try (Cursor c = db.query(DatabaseContract.RecycleBinItemsTable.TABLE_NAME, null,
                        DatabaseContract.RecycleBinItemsTable.COLUMN_RECOVERY_STATUS + " = ?",
                        new String[]{"RECOVERABLE"}, null, null,
                        DatabaseContract.RecycleBinItemsTable.COLUMN_DELETED_AT + " DESC")) {

                    if (c != null && c.moveToFirst()) {
                        int idCol = c.getColumnIndexOrThrow(DatabaseContract.RecycleBinItemsTable.COLUMN_ID);
                        int origCol = c.getColumnIndexOrThrow(DatabaseContract.RecycleBinItemsTable.COLUMN_ORIGINAL_FILE_REFERENCE);
                        int recCol = c.getColumnIndexOrThrow(DatabaseContract.RecycleBinItemsTable.COLUMN_RECOVERABLE_FILE_REFERENCE);
                        int nameCol = c.getColumnIndexOrThrow(DatabaseContract.RecycleBinItemsTable.COLUMN_ORIGINAL_FILENAME);
                        int sizeCol = c.getColumnIndexOrThrow(DatabaseContract.RecycleBinItemsTable.COLUMN_FILE_SIZE);
                        int dateCol = c.getColumnIndexOrThrow(DatabaseContract.RecycleBinItemsTable.COLUMN_DELETED_AT);

                        do {
                            String recRef = c.getString(recCol);
                            String name = c.getString(nameCol);
                            RecycleCategory cat = RecycleBinService.classifyItem(name, recRef);
                            loaded.add(new RecycleItem(
                                    c.getLong(idCol),
                                    c.getString(origCol),
                                    recRef,
                                    name,
                                    c.getLong(sizeCol),
                                    c.getLong(dateCol),
                                    cat
                            ));
                        } while (c.moveToNext());
                    }
                }
            } catch (Exception e) {
                AppLogger.e(TAG, "Error loading recycle bin items", e);
            }

            if (getActivity() == null) return;
            getActivity().runOnUiThread(() -> {
                if (!isAdded()) return;
                allItems.clear();
                allItems.addAll(loaded);
                applyCategoryFilter();
            });
        });
    }

    private void applyCategoryFilter() {
        filteredItems.clear();
        long totalBytes = 0L;
        for (RecycleItem item : allItems) {
            if (activeCategory == RecycleCategory.ALL || item.getCategory() == activeCategory) {
                filteredItems.add(item);
                totalBytes += Math.max(0L, item.getFileSize());
            }
        }

        adapter.setItems(filteredItems);

        int count = filteredItems.size();
        if (tvSummary != null) {
            String unit = count == 1 ? "item" : "items";
            tvSummary.setText(count + " " + unit + " • " + StorageStatsHelper.formatBytes(totalBytes));
        }

        if (btnRemoveCategory != null) {
            btnRemoveCategory.setText(removeButtonLabel(activeCategory));
            btnRemoveCategory.setEnabled(count > 0);
        }

        if (layoutEmpty != null) {
            layoutEmpty.setVisibility(count == 0 ? View.VISIBLE : View.GONE);
        }
        if (rvRecycleList != null) {
            rvRecycleList.setVisibility(count == 0 ? View.GONE : View.VISIBLE);
        }
        if (tvEmptyTitle != null) {
            tvEmptyTitle.setText(R.string.recycle_empty_title);
        }
        if (tvEmptySubtitle != null) {
            tvEmptySubtitle.setText(activeCategory == RecycleCategory.ALL
                    ? getString(R.string.recycle_empty_subtitle)
                    : "No deleted " + categoryDisplayName(activeCategory).toLowerCase(Locale.getDefault()) + " in Recycle Bin.");
        }
    }

    private void executeFolderRestore(RecycleItem item) {
        File source = new File(item.getRecoverableRef());
        File destination = new File(item.getOriginalRef());
        if (!source.isDirectory()) {
            Toast.makeText(requireContext(), "Recycle folder backup is missing.", Toast.LENGTH_SHORT).show();
            return;
        }
        executor.execute(() -> {
            try {
                copyDirectory(source, destination);
                SQLiteDatabase db = DatabaseHelper.getInstance(requireContext()).getWritableDatabase();
                ContentValues values = new ContentValues();
                values.put(DatabaseContract.RecycleBinItemsTable.COLUMN_RECOVERY_STATUS, "RESTORED");
                db.update(DatabaseContract.RecycleBinItemsTable.TABLE_NAME, values,
                        DatabaseContract.RecycleBinItemsTable.COLUMN_ID + " = ?",
                        new String[]{String.valueOf(item.getId())});
                RecycleBinService.deletePathRecursively(source);
                requireActivity().runOnUiThread(() -> {
                    Toast.makeText(requireContext(), "Folder restored successfully", Toast.LENGTH_SHORT).show();
                    loadRecycleBinItems();
                });
            } catch (Exception e) {
                requireActivity().runOnUiThread(() ->
                        Toast.makeText(requireContext(), "Folder restore failed: " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        });
    }

    private void copyDirectory(File source, File destination) throws Exception {
        if (!destination.exists() && !destination.mkdirs()) throw new Exception("Cannot create restore folder.");
        File[] children = source.listFiles();
        if (children == null) return;
        for (File child : children) {
            File target = new File(destination, child.getName());
            if (child.isDirectory()) {
                copyDirectory(child, target);
            } else {
                try (java.io.InputStream in = new java.io.FileInputStream(child);
                     java.io.OutputStream out = new java.io.FileOutputStream(target)) {
                    byte[] buffer = new byte[64 * 1024];
                    int read;
                    while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
                }
            }
        }
    }

    private void executeRestore(RecycleItem item, Uri destFolderUri) {
        final android.content.Context appCtx = requireContext().getApplicationContext();
        executor.execute(() -> {
            try {
                Uri sourceUri = Uri.fromFile(new File(item.getRecoverableRef()));
                FileRestoreService.RestoreResult result = FileRestoreService.restoreFile(
                        appCtx, sourceUri, destFolderUri, item.getFilename(), null
                );

                if (result.isSuccess()) {
                    SQLiteDatabase db = DatabaseHelper.getInstance(appCtx).getWritableDatabase();
                    ContentValues v = new ContentValues();
                    v.put(DatabaseContract.RecycleBinItemsTable.COLUMN_RECOVERY_STATUS, "RESTORED");
                    db.update(DatabaseContract.RecycleBinItemsTable.TABLE_NAME, v,
                            DatabaseContract.RecycleBinItemsTable.COLUMN_ID + " = ?",
                            new String[]{String.valueOf(item.getId())});

                    File f = new File(item.getRecoverableRef());
                    RecycleBinService.deletePathRecursively(f);

                    if (getActivity() == null) return;
                    getActivity().runOnUiThread(() -> {
                        if (!isAdded()) return;
                        Toast.makeText(requireContext(), "File restored successfully", Toast.LENGTH_SHORT).show();
                        loadRecycleBinItems();
                    });
                } else {
                    if (getActivity() == null) return;
                    getActivity().runOnUiThread(() -> {
                        if (!isAdded()) return;
                        Toast.makeText(requireContext(), "Restore failed: " + result.getErrorMessage(), Toast.LENGTH_SHORT).show();
                    });
                }
            } catch (Exception e) {
                AppLogger.e(TAG, "Error executing restore", e);
                if (getActivity() == null) return;
                getActivity().runOnUiThread(() -> {
                    if (!isAdded()) return;
                    Toast.makeText(requireContext(), "Restore failed: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
            }
        });
    }

    private void confirmPermanentDeleteSingle(RecycleItem item) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.recycle_confirm_delete_title)
                .setMessage("Are you sure you want to permanently delete '" + item.getFilename()
                        + "' (" + StorageStatsHelper.formatBytes(item.getFileSize())
                        + ")? This action cannot be undone.")
                .setPositiveButton(R.string.recycle_delete_permanently, (dialog, which) ->
                        executePermanentDelete(Collections.singletonList(toTarget(item))))
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private void confirmPermanentDeleteCategory() {
        if (filteredItems.isEmpty()) return;

        long totalBytes = 0L;
        List<RecycleTarget> targets = new ArrayList<>();
        for (RecycleItem item : filteredItems) {
            totalBytes += Math.max(0L, item.getFileSize());
            targets.add(toTarget(item));
        }

        String label = activeCategory == RecycleCategory.ALL
                ? "all items"
                : categoryDisplayName(activeCategory).toLowerCase(Locale.getDefault());
        String title = activeCategory == RecycleCategory.ALL
                ? "Permanently Remove All?"
                : "Permanently Remove " + categoryDisplayName(activeCategory) + "?";
        String message = "Permanently delete " + targets.size() + " " + label
                + " (" + StorageStatsHelper.formatBytes(totalBytes)
                + ") from the Recycle Bin?\n\nThis action cannot be undone.";

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton(R.string.recycle_delete_permanently, (dialog, which) ->
                        executePermanentDelete(targets))
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private void executePermanentDelete(List<RecycleTarget> targets) {
        if (btnRemoveCategory != null) btnRemoveCategory.setEnabled(false);
        final android.content.Context appCtx = requireContext().getApplicationContext();
        executor.execute(() -> {
            RecycleBinService.PermanentDeleteResult result = RecycleBinService.permanentlyDelete(appCtx, targets);
            if (getActivity() == null) return;
            getActivity().runOnUiThread(() -> {
                if (!isAdded()) return;
                String msg;
                if (result.getFailedCount() == 0) {
                    msg = "Permanently deleted " + result.getDeletedCount()
                            + " item(s) (" + StorageStatsHelper.formatBytes(result.getFreedBytes()) + " freed).";
                } else {
                    msg = "Deleted " + result.getDeletedCount()
                            + ", failed " + result.getFailedCount()
                            + (result.getFirstError().isEmpty() ? "" : ": " + result.getFirstError());
                }
                Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show();
                loadRecycleBinItems();
            });
        });
    }

    private RecycleTarget toTarget(RecycleItem item) {
        return new RecycleTarget(item.getId(), item.getRecoverableRef(), item.getFilename(), item.getFileSize());
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        executor.shutdown();
    }

    public static class RecycleBinAdapter extends RecyclerView.Adapter<RecycleBinAdapter.RecycleViewHolder> {

        public interface RecycleListener {
            void onRestore(RecycleItem item);
            void onDelete(RecycleItem item);
        }

        private final List<RecycleItem> items = new ArrayList<>();
        private final RecycleListener listener;

        public RecycleBinAdapter(RecycleListener listener) {
            this.listener = listener;
        }

        public void setItems(List<RecycleItem> newItems) {
            items.clear();
            if (newItems != null) items.addAll(newItems);
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public RecycleViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_file_list, parent, false);
            return new RecycleViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull RecycleViewHolder holder, int position) {
            holder.bind(items.get(position), listener);
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        public static class RecycleViewHolder extends RecyclerView.ViewHolder {
            private final ImageView ivIcon;
            private final TextView tvName;
            private final TextView tvMeta;
            private final ImageButton btnMore;

            public RecycleViewHolder(@NonNull View itemView) {
                super(itemView);
                ivIcon = itemView.findViewById(R.id.iv_file_icon);
                tvName = itemView.findViewById(R.id.tv_file_name);
                tvMeta = itemView.findViewById(R.id.tv_file_details);
                btnMore = itemView.findViewById(R.id.btn_file_more);
            }

            public void bind(RecycleItem item, RecycleListener listener) {
                if (item == null) return;
                tvName.setText(item.getFilename());

                if (ivIcon != null) {
                    ivIcon.setImageResource(item.getCategory() == RecycleCategory.FOLDERS
                            ? R.drawable.ic_folder
                            : R.drawable.ic_files);
                }

                SimpleDateFormat sdf = new SimpleDateFormat("MMM dd, yyyy HH:mm", Locale.getDefault());
                String dateStr = sdf.format(new Date(item.getDeletedAt()));
                tvMeta.setText(StorageStatsHelper.formatBytes(item.getFileSize()) + " • Deleted: " + dateStr);

                itemView.setOnClickListener(v -> {
                    if (listener != null) listener.onRestore(item);
                });
                itemView.setOnLongClickListener(v -> {
                    if (listener != null) listener.onDelete(item);
                    return true;
                });
                if (btnMore != null) {
                    btnMore.setOnClickListener(v -> {
                        PopupMenu popup = new PopupMenu(v.getContext(), v);
                        popup.getMenu().add(0, 1, 0, R.string.recycle_restore);
                        popup.getMenu().add(0, 2, 1, R.string.recycle_delete_permanently);
                        popup.setOnMenuItemClickListener(menuItem -> {
                            if (listener == null) return false;
                            if (menuItem.getItemId() == 1) {
                                listener.onRestore(item);
                                return true;
                            } else if (menuItem.getItemId() == 2) {
                                listener.onDelete(item);
                                return true;
                            }
                            return false;
                        });
                        popup.show();
                    });
                }
            }
        }
    }
}
