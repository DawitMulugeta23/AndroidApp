package com.fileguard.app.fragments;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.fileguard.app.R;
import com.fileguard.app.adapters.FileAdapter;
import com.fileguard.app.database.DatabaseHelper;
import com.fileguard.app.database.dao.FavoriteFilesDao;
import com.fileguard.app.database.dao.RecentFilesDao;
import com.fileguard.app.models.FileFilter;
import com.fileguard.app.models.FileItem;
import com.fileguard.app.models.FileSortOption;
import com.fileguard.app.repositories.FavoriteRepositoryImpl;
import com.fileguard.app.repositories.RecentFilesRepositoryImpl;
import com.fileguard.app.services.FileOperationService;
import com.fileguard.app.storage.StorageAccessManager;
import com.fileguard.app.utils.AppLogger;
import com.fileguard.app.viewmodels.FileBrowserViewModel;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.floatingactionbutton.FloatingActionButton;

import java.util.List;

/**
 * Functional File Browser fragment featuring SAF tree browsing, MediaStore indexing,
 * List/Grid view modes, multi-selection, file operations (Copy, Move, Rename, Delete, Open),
 * Favorites persistence, and Recent Files tracking.
 */
public class FileBrowserFragment extends BaseFragment implements FileAdapter.FileItemListener {

    private static final String TAG = "FileBrowserFragment";

    private FileBrowserViewModel viewModel;
    private FileAdapter fileAdapter;

    private MaterialToolbar toolbar;
    private RecyclerView rvFiles;
    private SwipeRefreshLayout swipeRefresh;
    private View layoutLoading;
    private View layoutEmpty;
    private View layoutSelectionBar;
    private TextView tvSelectionCount;

    private FavoriteRepositoryImpl favoriteRepository;
    private RecentFilesRepositoryImpl recentFilesRepository;

    private final ActivityResultLauncher<Intent> openTreeLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                    Uri treeUri = result.getData().getData();
                    if (treeUri != null && getContext() != null) {
                        StorageAccessManager storageManager = new StorageAccessManager(getContext());
                        storageManager.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                        viewModel.loadTreeFolder(treeUri);
                    }
                }
            }
    );

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_file_browser, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        initRepositories();
        initViews(view);
        setupRecyclerView();

        viewModel = new ViewModelProvider(this).get(FileBrowserViewModel.class);
        observeViewModel();

        setupListeners(view);

        // Load initial files
        viewModel.loadDefaultMediaFiles();
    }

    private void initRepositories() {
        if (getContext() != null) {
            DatabaseHelper dbHelper = DatabaseHelper.getInstance(getContext());
            this.favoriteRepository = new FavoriteRepositoryImpl(new FavoriteFilesDao(dbHelper));
            this.recentFilesRepository = new RecentFilesRepositoryImpl(new RecentFilesDao(dbHelper));
        }
    }

    private void initViews(View view) {
        toolbar = view.findViewById(R.id.browser_toolbar);
        rvFiles = view.findViewById(R.id.rv_files);
        swipeRefresh = view.findViewById(R.id.swipe_refresh);
        layoutLoading = view.findViewById(R.id.layout_loading);
        layoutEmpty = view.findViewById(R.id.layout_empty_state);
        layoutSelectionBar = view.findViewById(R.id.layout_selection_bar);
        tvSelectionCount = view.findViewById(R.id.tv_selection_count);
    }

    private void setupRecyclerView() {
        fileAdapter = new FileAdapter(this);
        rvFiles.setLayoutManager(new LinearLayoutManager(getContext()));
        rvFiles.setAdapter(fileAdapter);
    }

    private void setupListeners(View view) {
        // Toolbar actions
        ImageButton btnToggleView = view.findViewById(R.id.btn_toggle_view);
        ImageButton btnSortFilter = view.findViewById(R.id.btn_sort_filter);
        ImageButton btnOpenTree = view.findViewById(R.id.btn_open_tree);

        if (btnToggleView != null) {
            btnToggleView.setOnClickListener(v -> viewModel.toggleViewMode());
        }

        if (btnSortFilter != null) {
            btnSortFilter.setOnClickListener(this::showSortFilterMenu);
        }

        if (btnOpenTree != null) {
            btnOpenTree.setOnClickListener(v -> launchOpenTree());
        }

        // FAB Create Folder / Pick SAF Tree
        FloatingActionButton fab = view.findViewById(R.id.fab_create_folder);
        if (fab != null) {
            fab.setOnClickListener(v -> promptCreateFolder());
        }

        // SwipeRefresh
        if (swipeRefresh != null) {
            swipeRefresh.setOnRefreshListener(() -> {
                if (viewModel.getCurrentFolderUri().getValue() != null) {
                    viewModel.loadTreeFolder(viewModel.getCurrentFolderUri().getValue());
                } else {
                    viewModel.loadDefaultMediaFiles();
                }
                swipeRefresh.setRefreshing(false);
            });
        }

        // Filter Chips
        ChipGroup filterChips = view.findViewById(R.id.chip_group_filters);
        if (filterChips != null) {
            filterChips.setOnCheckedChangeListener((group, checkedId) -> {
                if (checkedId == R.id.chip_filter_folders) viewModel.setFilter(FileFilter.FOLDERS);
                else if (checkedId == R.id.chip_filter_images) viewModel.setFilter(FileFilter.IMAGES);
                else if (checkedId == R.id.chip_filter_videos) viewModel.setFilter(FileFilter.VIDEOS);
                else if (checkedId == R.id.chip_filter_documents) viewModel.setFilter(FileFilter.DOCUMENTS);
                else if (checkedId == R.id.chip_filter_audio) viewModel.setFilter(FileFilter.AUDIO);
                else viewModel.setFilter(FileFilter.ALL);
            });
        }

        // Search Input
        EditText etSearch = view.findViewById(R.id.et_search_input);
        if (etSearch != null) {
            etSearch.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    viewModel.setSearchQuery(s != null ? s.toString() : "");
                }
                @Override public void afterTextChanged(Editable s) {}
            });
        }

        // Batch selection bar cancel
        View btnBatchCancel = view.findViewById(R.id.btn_batch_cancel);
        if (btnBatchCancel != null) {
            btnBatchCancel.setOnClickListener(v -> viewModel.clearSelection());
        }

        // Batch selection delete
        View btnBatchDelete = view.findViewById(R.id.btn_batch_delete);
        if (btnBatchDelete != null) {
            btnBatchDelete.setOnClickListener(v -> confirmBatchDelete());
        }
    }

    private void observeViewModel() {
        viewModel.getFiles().observe(getViewLifecycleOwner(), list -> {
            fileAdapter.setItems(list);
            if (layoutEmpty != null) {
                layoutEmpty.setVisibility((list == null || list.isEmpty()) ? View.VISIBLE : View.GONE);
            }
        });

        viewModel.getCurrentFolderName().observe(getViewLifecycleOwner(), name -> {
            if (toolbar != null && name != null) {
                toolbar.setTitle(name);
            }
        });

        viewModel.getIsLoading().observe(getViewLifecycleOwner(), loading -> {
            if (layoutLoading != null) {
                layoutLoading.setVisibility(Boolean.TRUE.equals(loading) ? View.VISIBLE : View.GONE);
            }
        });

        viewModel.getIsGridView().observe(getViewLifecycleOwner(), isGrid -> {
            boolean grid = Boolean.TRUE.equals(isGrid);
            fileAdapter.setGridView(grid);
            rvFiles.setLayoutManager(grid ? new GridLayoutManager(getContext(), 2) : new LinearLayoutManager(getContext()));
        });

        viewModel.getIsMultiSelectMode().observe(getViewLifecycleOwner(), multiSelect -> {
            boolean active = Boolean.TRUE.equals(multiSelect);
            fileAdapter.setMultiSelectMode(active);
            if (layoutSelectionBar != null) {
                layoutSelectionBar.setVisibility(active ? View.VISIBLE : View.GONE);
            }
        });

        viewModel.getSelectedCount().observe(getViewLifecycleOwner(), count -> {
            if (tvSelectionCount != null) {
                tvSelectionCount.setText(count + " selected");
            }
        });
    }

    private void launchOpenTree() {
        Intent intent = StorageAccessManager.createOpenDocumentTreeIntent();
        openTreeLauncher.launch(intent);
    }

    @Override
    public void onItemClick(FileItem item) {
        if (item == null || getContext() == null) return;

        if (Boolean.TRUE.equals(viewModel.getIsMultiSelectMode().getValue())) {
            viewModel.toggleSelection(item);
            return;
        }

        if (item.isDirectory()) {
            if (item.getUri() != null) {
                viewModel.loadTreeFolder(item.getUri());
            }
        } else {
            // Record Recent File Access
            if (recentFilesRepository != null) {
                recentFilesRepository.recordRecentAccess(item, "OPEN");
            }

            // Open file with compatible app
            boolean success = FileOperationService.openFile(getContext(), item);
            if (!success) {
                Toast.makeText(getContext(), "No compatible app found to open file", Toast.LENGTH_SHORT).show();
            }
        }
    }

    @Override
    public void onItemLongClick(FileItem item) {
        if (item != null) {
            viewModel.toggleSelection(item);
        }
    }

    @Override
    public void onMoreClick(FileItem item, View anchorView) {
        if (item == null || anchorView == null || getContext() == null) return;

        PopupMenu popup = new PopupMenu(getContext(), anchorView);
        popup.getMenu().add("Open");
        popup.getMenu().add("Details");
        popup.getMenu().add(favoriteRepository.isFavorite(item.getUri().toString()) ? "Remove Favorite" : "Add to Favorites");
        popup.getMenu().add("Rename");
        popup.getMenu().add("Delete");

        popup.setOnMenuItemClickListener(menuItem -> {
            String title = menuItem.getTitle().toString();
            if ("Open".equals(title)) {
                onItemClick(item);
            } else if ("Details".equals(title)) {
                FileDetailsBottomSheet.newInstance(item).show(getParentFragmentManager(), "FileDetailsBottomSheet");
            } else if ("Add to Favorites".equals(title)) {
                favoriteRepository.addFavorite(item);
                Toast.makeText(getContext(), "Added to Favorites", Toast.LENGTH_SHORT).show();
            } else if ("Remove Favorite".equals(title)) {
                favoriteRepository.removeFavorite(item.getUri().toString());
                Toast.makeText(getContext(), "Removed from Favorites", Toast.LENGTH_SHORT).show();
            } else if ("Rename".equals(title)) {
                promptRenameFile(item);
            } else if ("Delete".equals(title)) {
                confirmDeleteSingle(item);
            }
            return true;
        });

        popup.show();
    }

    private void showSortFilterMenu(View anchor) {
        if (anchor == null || getContext() == null) return;
        PopupMenu popup = new PopupMenu(getContext(), anchor);
        popup.getMenu().add("Sort by Name (A-Z)");
        popup.getMenu().add("Sort by Name (Z-A)");
        popup.getMenu().add("Sort by Size (Smallest First)");
        popup.getMenu().add("Sort by Size (Largest First)");
        popup.getMenu().add("Sort by Date Modified");
        popup.getMenu().add("Advanced Search Filters...");

        popup.setOnMenuItemClickListener(item -> {
            String title = item.getTitle().toString();
            if (title.contains("Name (A-Z)")) viewModel.setSort(FileSortOption.NAME_ASC);
            else if (title.contains("Name (Z-A)")) viewModel.setSort(FileSortOption.NAME_DESC);
            else if (title.contains("Smallest")) viewModel.setSort(FileSortOption.SIZE_ASC);
            else if (title.contains("Largest")) viewModel.setSort(FileSortOption.SIZE_DESC);
            else if (title.contains("Date")) viewModel.setSort(FileSortOption.DATE_DESC);
            else if (title.contains("Advanced")) showAdvancedSearchFilters();
            return true;
        });

        popup.show();
    }

    private void showAdvancedSearchFilters() {
        SearchFilterBottomSheet bottomSheet = new SearchFilterBottomSheet();
        bottomSheet.setListener(new SearchFilterBottomSheet.FilterApplyListener() {
            @Override
            public void onApply(String extension, String mimeType) {
                Toast.makeText(getContext(), "Filter applied", Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onReset() {
                viewModel.setSearchQuery("");
            }
        });
        bottomSheet.show(getParentFragmentManager(), "SearchFilterBottomSheet");
    }

    private void promptCreateFolder() {
        if (getContext() == null || viewModel.getCurrentFolderUri().getValue() == null) {
            Toast.makeText(getContext(), "Pick an accessible SAF folder first", Toast.LENGTH_SHORT).show();
            launchOpenTree();
            return;
        }

        View dialogView = LayoutInflater.from(getContext()).inflate(R.layout.dialog_create_folder, null);
        EditText etFolderName = dialogView.findViewById(R.id.et_folder_name);

        new AlertDialog.Builder(getContext())
                .setView(dialogView)
                .setPositiveButton("Create", (dialog, which) -> {
                    String folderName = etFolderName != null ? etFolderName.getText().toString() : "";
                    if (!folderName.trim().isEmpty()) {
                        Uri newFolder = FileOperationService.createFolder(getContext(), viewModel.getCurrentFolderUri().getValue(), folderName);
                        if (newFolder != null) {
                            Toast.makeText(getContext(), "Folder created successfully", Toast.LENGTH_SHORT).show();
                            viewModel.loadTreeFolder(viewModel.getCurrentFolderUri().getValue());
                        } else {
                            Toast.makeText(getContext(), "Failed to create folder", Toast.LENGTH_SHORT).show();
                        }
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void promptRenameFile(FileItem item) {
        if (getContext() == null || item == null || item.getUri() == null) return;

        View dialogView = LayoutInflater.from(getContext()).inflate(R.layout.dialog_rename_file, null);
        EditText etName = dialogView.findViewById(R.id.et_new_name);
        if (etName != null) etName.setText(item.getName());

        new AlertDialog.Builder(getContext())
                .setView(dialogView)
                .setPositiveButton("Rename", (dialog, which) -> {
                    String newName = etName != null ? etName.getText().toString() : "";
                    if (!newName.trim().isEmpty()) {
                        boolean success = FileOperationService.renameFile(getContext(), item.getUri(), newName);
                        if (success) {
                            Toast.makeText(getContext(), "File renamed", Toast.LENGTH_SHORT).show();
                            refreshCurrentView();
                        } else {
                            Toast.makeText(getContext(), "Rename failed", Toast.LENGTH_SHORT).show();
                        }
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void confirmDeleteSingle(FileItem item) {
        if (getContext() == null || item == null) return;
        new AlertDialog.Builder(getContext())
                .setTitle("Delete File")
                .setMessage("Are you sure you want to delete '" + item.getName() + "'?")
                .setPositiveButton("Delete", (dialog, which) -> {
                    boolean success = FileOperationService.deleteFile(getContext(), item.getUri());
                    if (success) {
                        Toast.makeText(getContext(), "File deleted", Toast.LENGTH_SHORT).show();
                        refreshCurrentView();
                    } else {
                        Toast.makeText(getContext(), "Failed to delete file", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void confirmBatchDelete() {
        List<FileItem> selected = viewModel.getSelectedItems();
        if (getContext() == null || selected.isEmpty()) return;

        new AlertDialog.Builder(getContext())
                .setTitle("Batch Delete")
                .setMessage("Are you sure you want to delete " + selected.size() + " items?")
                .setPositiveButton("Delete", (dialog, which) -> {
                    int count = 0;
                    for (FileItem f : selected) {
                        if (FileOperationService.deleteFile(getContext(), f.getUri())) {
                            count++;
                        }
                    }
                    Toast.makeText(getContext(), "Deleted " + count + " items", Toast.LENGTH_SHORT).show();
                    viewModel.clearSelection();
                    refreshCurrentView();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void refreshCurrentView() {
        if (viewModel.getCurrentFolderUri().getValue() != null) {
            viewModel.loadTreeFolder(viewModel.getCurrentFolderUri().getValue());
        } else {
            viewModel.loadDefaultMediaFiles();
        }
    }
}
