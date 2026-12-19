package com.fileguard.app.fragments;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.PopupMenu;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.fileguard.app.R;
import com.fileguard.app.adapters.FileAdapter;
import com.fileguard.app.models.FileItem;
import com.fileguard.app.services.FileOperationService;
import com.fileguard.app.viewmodels.FavoritesViewModel;
import com.google.android.material.appbar.MaterialToolbar;

/**
 * Functional Favorites fragment displaying persistent bookmarked files.
 */
public class FavoritesFragment extends BaseFragment implements FileAdapter.FileItemListener {

    private FavoritesViewModel viewModel;
    private FileAdapter adapter;
    private View layoutEmpty;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_favorites, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        MaterialToolbar toolbar = view.findViewById(R.id.favorites_toolbar);
        if (toolbar != null) {
            toolbar.setTitle(R.string.tool_favorites);
        }

        RecyclerView rv = view.findViewById(R.id.rv_favorites);
        layoutEmpty = view.findViewById(R.id.layout_empty_favorites);

        adapter = new FileAdapter(this);
        rv.setLayoutManager(new LinearLayoutManager(getContext()));
        rv.setAdapter(adapter);

        viewModel = new ViewModelProvider(this).get(FavoritesViewModel.class);
        viewModel.getFavorites().observe(getViewLifecycleOwner(), list -> {
            adapter.setItems(list);
            if (layoutEmpty != null) {
                layoutEmpty.setVisibility((list == null || list.isEmpty()) ? View.VISIBLE : View.GONE);
            }
        });

        viewModel.loadFavorites();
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
        // Option to inspect details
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
        popup.getMenu().add("Remove from Favorites");

        popup.setOnMenuItemClickListener(menuItem -> {
            String title = menuItem.getTitle().toString();
            if ("Open".equals(title)) {
                onItemClick(item);
            } else if ("Details".equals(title)) {
                FileDetailsBottomSheet.newInstance(item).show(getParentFragmentManager(), "FileDetailsBottomSheet");
            } else if ("Remove from Favorites".equals(title)) {
                viewModel.removeFavorite(item);
                Toast.makeText(getContext(), "Removed from Favorites", Toast.LENGTH_SHORT).show();
            }
            return true;
        });

        popup.show();
    }
}
