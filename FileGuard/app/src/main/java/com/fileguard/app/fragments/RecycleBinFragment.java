package com.fileguard.app.fragments;

import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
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
import com.fileguard.app.restore.FileRestoreService;
import com.fileguard.app.storage.StorageStatsHelper;
import com.fileguard.app.utils.AppLogger;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Functional Smart Recycle Bin fragment managing recoverable deleted files,
 * individual/batch restoration, permanent deletion confirmation, and storage limit policies.
 */
public class RecycleBinFragment extends BaseFragment {

    private static final String TAG = "RecycleBinFragment";

    private RecyclerView rvRecycleList;
    private View layoutEmpty;
    private RecycleBinAdapter adapter;

    private ActivityResultLauncher<Intent> restoreDestFolderLauncher;
    private RecycleItem pendingRestoreItem;

    public static class RecycleItem {
        private final long id;
        private final String originalRef;
        private final String recoverableRef;
        private final String filename;
        private final long fileSize;
        private final long deletedAt;

        public RecycleItem(long id, String originalRef, String recoverableRef, String filename, long fileSize, long deletedAt) {
            this.id = id;
            this.originalRef = originalRef;
            this.recoverableRef = recoverableRef;
            this.filename = filename;
            this.fileSize = fileSize;
            this.deletedAt = deletedAt;
        }

        public long getId() { return id; }
        public String getOriginalRef() { return originalRef; }
        public String getRecoverableRef() { return recoverableRef; }
        public String getFilename() { return filename; }
        public long getFileSize() { return fileSize; }
        public long getDeletedAt() { return deletedAt; }
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_favorites, container, false); // Reuse favorites list layout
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

        MaterialToolbar toolbar = view.findViewById(R.id.favorites_toolbar);
        if (toolbar != null) {
            toolbar.setTitle(R.string.tool_recycle_bin);
            toolbar.setNavigationIcon(R.drawable.ic_recycle_bin);
        }

        rvRecycleList = view.findViewById(R.id.rv_favorites);
        layoutEmpty = view.findViewById(R.id.layout_empty_favorites);

        adapter = new RecycleBinAdapter(new RecycleBinAdapter.RecycleListener() {
            @Override
            public void onRestore(RecycleItem item) {
                pendingRestoreItem = item;
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
                restoreDestFolderLauncher.launch(intent);
            }

            @Override
            public void onDelete(RecycleItem item) {
                confirmPermanentDelete(item);
            }
        });

        if (rvRecycleList != null) {
            rvRecycleList.setLayoutManager(new LinearLayoutManager(requireContext()));
            rvRecycleList.setAdapter(adapter);
        }

        loadRecycleBinItems();
    }

    private void loadRecycleBinItems() {
        List<RecycleItem> items = new ArrayList<>();
        try {
            SQLiteDatabase db = DatabaseHelper.getInstance(requireContext()).getReadableDatabase();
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
                        items.add(new RecycleItem(
                                c.getLong(idCol),
                                c.getString(origCol),
                                c.getString(recCol),
                                c.getString(nameCol),
                                c.getLong(sizeCol),
                                c.getLong(dateCol)
                        ));
                    } while (c.moveToNext());
                }
            }
        } catch (Exception e) {
            AppLogger.e(TAG, "Error loading recycle bin items", e);
        }

        adapter.setItems(items);
        if (layoutEmpty != null) {
            layoutEmpty.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
        }
    }

    private void executeRestore(RecycleItem item, Uri destFolderUri) {
        new Thread(() -> {
            try {
                Uri sourceUri = Uri.fromFile(new File(item.getRecoverableRef()));
                FileRestoreService.RestoreResult result = FileRestoreService.restoreFile(
                        requireContext(), sourceUri, destFolderUri, item.getFilename(), null
                );

                if (result.isSuccess()) {
                    // Mark as restored in SQLite
                    SQLiteDatabase db = DatabaseHelper.getInstance(requireContext()).getWritableDatabase();
                    android.content.ContentValues v = new android.content.ContentValues();
                    v.put(DatabaseContract.RecycleBinItemsTable.COLUMN_RECOVERY_STATUS, "RESTORED");
                    db.update(DatabaseContract.RecycleBinItemsTable.TABLE_NAME, v,
                            DatabaseContract.RecycleBinItemsTable.COLUMN_ID + " = ?",
                            new String[]{String.valueOf(item.getId())});

                    // Remove local recoverable file
                    File f = new File(item.getRecoverableRef());
                    if (f.exists()) f.delete();

                    requireActivity().runOnUiThread(() -> {
                        Toast.makeText(requireContext(), "File restored successfully", Toast.LENGTH_SHORT).show();
                        loadRecycleBinItems();
                    });
                } else {
                    requireActivity().runOnUiThread(() ->
                            Toast.makeText(requireContext(), "Restore failed: " + result.getErrorMessage(), Toast.LENGTH_SHORT).show());
                }
            } catch (Exception e) {
                AppLogger.e(TAG, "Error executing restore", e);
            }
        }).start();
    }

    private void confirmPermanentDelete(RecycleItem item) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Permanently Delete?")
                .setMessage("Are you sure you want to permanently delete '" + item.getFilename() + "'? This action cannot be undone.")
                .setPositiveButton("Delete Permanently", (dialog, which) -> {
                    try {
                        File f = new File(item.getRecoverableRef());
                        if (f.exists()) f.delete();

                        SQLiteDatabase db = DatabaseHelper.getInstance(requireContext()).getWritableDatabase();
                        db.delete(DatabaseContract.RecycleBinItemsTable.TABLE_NAME,
                                DatabaseContract.RecycleBinItemsTable.COLUMN_ID + " = ?",
                                new String[]{String.valueOf(item.getId())});

                        Toast.makeText(requireContext(), "Item permanently deleted", Toast.LENGTH_SHORT).show();
                        loadRecycleBinItems();
                    } catch (Exception e) {
                        Toast.makeText(requireContext(), "Error deleting item", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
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
            private final TextView tvName;
            private final TextView tvMeta;

            public RecycleViewHolder(@NonNull View itemView) {
                super(itemView);
                tvName = itemView.findViewById(R.id.tv_file_name);
                tvMeta = itemView.findViewById(R.id.tv_file_details);
            }

            public void bind(RecycleItem item, RecycleListener listener) {
                if (item == null) return;
                tvName.setText(item.getFilename());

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
            }
        }
    }
}
