package com.fileguard.app.fragments;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.PopupMenu;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.fileguard.app.R;
import com.fileguard.app.adapters.FileAdapter;
import com.fileguard.app.models.FileItem;
import com.fileguard.app.services.FileOperationService;
import com.fileguard.app.viewmodels.RecentFilesViewModel;
import com.google.android.material.appbar.MaterialToolbar;

/**
 * Functional Recent Files fragment tracking recently accessed files and user operation logs.
 */
public class RecentFilesFragment extends BaseFragment implements FileAdapter.FileItemListener {

    private RecentFilesViewModel viewModel;
    private FileAdapter adapter;
    private View layoutEmpty;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_recent_files, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        MaterialToolbar toolbar = view.findViewById(R.id.recents_toolbar);
        if (toolbar != null) {
            toolbar.setTitle(R.string.tool_recent_files);
        }

        Button btnClear = view.findViewById(R.id.btn_clear_recents);
        if (btnClear != null) {
            btnClear.setOnClickListener(v -> confirmClearRecents());
        }

        RecyclerView rv = view.findViewById(R.id.rv_recents);
        layoutEmpty = view.findViewById(R.id.layout_empty_recents);

        adapter = new FileAdapter(this);
        rv.setLayoutManager(new LinearLayoutManager(getContext()));
        rv.setAdapter(adapter);

        viewModel = new ViewModelProvider(this).get(RecentFilesViewModel.class);
        viewModel.getRecentFiles().observe(getViewLifecycleOwner(), list -> {
            adapter.setItems(list);
            if (layoutEmpty != null) {
                layoutEmpty.setVisibility((list == null || list.isEmpty()) ? View.VISIBLE : View.GONE);
            }
        });

        viewModel.loadRecentFiles();
    }

    private void confirmClearRecents() {
        if (getContext() == null) return;
        new AlertDialog.Builder(getContext())
                .setTitle("Clear History")
                .setMessage("Are you sure you want to clear all recent files history?")
                .setPositiveButton("Clear", (dialog, which) -> {
                    viewModel.clearAllRecents();
                    Toast.makeText(getContext(), "Recent history cleared", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    @Override
    public void onItemClick(FileItem item) {
        if (item == null || getContext() == null) return;
        boolean success = FileOperationService.openFile(getContext(), item);
        if (!success) {
            Toast.makeText(getContext(), "Cannot open file reference", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onItemLongClick(FileItem item) {
        if (item != null) {
            FileDetailsBottomSheet.newInstance(item).show(getParentFragmentManager(), "FileDetailsBottomSheet");
        }
    }

    @Override
    public void onMoreClick(FileItem item, View anchorView) {
        if (item == null || anchorView == null || getContext() == null) return;
        PopupMenu popup = new PopupMenu(getContext(), anchorView);
        popup.getMenu().add("Open");
        popup.getMenu().add("Details");
        popup.getMenu().add("Remove from Recents");

        popup.setOnMenuItemClickListener(menuItem -> {
            String title = menuItem.getTitle().toString();
            if ("Open".equals(title)) {
                onItemClick(item);
            } else if ("Details".equals(title)) {
                FileDetailsBottomSheet.newInstance(item).show(getParentFragmentManager(), "FileDetailsBottomSheet");
            } else if ("Remove from Recents".equals(title)) {
                viewModel.removeRecentItem(item);
                Toast.makeText(getContext(), "Removed from Recents", Toast.LENGTH_SHORT).show();
            }
            return true;
        });

        popup.show();
    }
}
