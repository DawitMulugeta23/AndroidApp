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
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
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
import com.fileguard.app.models.FileBrowserMode;
import com.fileguard.app.models.FileFilter;
import com.fileguard.app.models.FileItem;
import com.fileguard.app.models.FileSortOption;
import com.fileguard.app.repositories.FavoriteRepositoryImpl;
import com.fileguard.app.repositories.RecentFilesRepositoryImpl;
import com.fileguard.app.security.fileencryption.CryptoOperationMode;
import com.fileguard.app.security.fileencryption.FileEncryptionManager;
import com.fileguard.app.services.FileOperationService;
import com.fileguard.app.storage.StorageAccessManager;
import com.fileguard.app.storage.StorageDeviceDetector;
import com.fileguard.app.storage.StorageStatsHelper;
import com.fileguard.app.vault.LockedItemsStore;
import com.fileguard.app.vault.PhysicalVaultManager;
import com.fileguard.app.security.IntrusionCaptureManager;
import com.fileguard.app.recyclebin.RecycleBinService;
import com.fileguard.app.utils.PermissionManager;
import com.fileguard.app.viewmodels.FileBrowserViewModel;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.android.material.floatingactionbutton.FloatingActionButton;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Shared FileGuard internal file browser supporting:
 *   - BROWSE: full file browsing and management
 *   - SOURCE_FILE_SELECTION: single file selection with no extension filtering
 *   - MULTI_FILE_SELECTION: multiple file selection across folders with rectangle checkmark boxes
 *   - DESTINATION_FOLDER_SELECTION: single destination folder selection with proposed output display
 */
public class FileBrowserFragment extends BaseFragment implements FileAdapter.FileItemListener {
    private LockedItemsStore lockedItemsStore;

    public static final String ARG_BROWSER_MODE = "arg_browser_mode";
    public static final String ARG_REQUEST_KEY = "arg_request_key";
    public static final String ARG_PROPOSED_FILENAME = "arg_proposed_filename";
    public static final String ARG_INITIAL_DIR = "target_dir";
    public static final String ARG_BLOCK_ENCRYPTED = "arg_block_encrypted";

    public static final String RESULT_CANCELLED = "result_cancelled";
    public static final String RESULT_SELECTED_URI = "result_selected_uri";
    public static final String RESULT_SELECTED_PATH = "result_selected_path";
    public static final String RESULT_SELECTED_NAME = "result_selected_name";
    public static final String RESULT_SELECTED_LOCATION = "result_selected_location";
    public static final String RESULT_SELECTED_SIZE = "result_selected_size";
    public static final String RESULT_SELECTED_MIME = "result_selected_mime";
    public static final String RESULT_IS_DIRECTORY = "result_is_directory";

    public static final String RESULT_SELECTED_URIS = "result_selected_uris";
    public static final String RESULT_SELECTED_PATHS = "result_selected_paths";
    public static final String RESULT_SELECTED_NAMES = "result_selected_names";
    public static final String RESULT_SELECTED_LOCATIONS = "result_selected_locations";
    public static final String RESULT_SELECTED_SIZES = "result_selected_sizes";
    public static final String RESULT_SELECTED_MIMES = "result_selected_mimes";

    private FileBrowserMode browserMode = FileBrowserMode.BROWSE;
    private String requestKey = "";
    private String proposedOutputFilename = "";
    private boolean blockEncryptedFiles = false;

    private FileBrowserViewModel viewModel;
    private FileAdapter fileAdapter;

    private MaterialToolbar toolbar;
    private RecyclerView rvFiles;
    private SwipeRefreshLayout swipeRefresh;
    private View layoutLoading;
    private View layoutEmpty;
    private View layoutSelectionBar;
    private TextView tvSelectionCount;
    private View layoutFilterChips;
    private ImageButton btnOpenTree;
    private ImageButton btnSortFilter;
    private FloatingActionButton fabCreateFolder;

    private LinearLayout layoutBreadcrumbs;
    private HorizontalScrollView scrollBreadcrumbs;
    private LinearLayout layoutStorageVolumes;

    private View layoutPermissionBanner;
    private TextView tvPermissionBannerText;
    private MaterialButton btnGrantAllFiles;
    private MaterialButton btnBannerSaf;

    private View layoutPickerBar;
    private TextView tvPickerTitle;
    private TextView tvPickerSubtitle;
    private MaterialButton btnPickerCancel;
    private MaterialButton btnPickerConfirm;

    private FavoriteRepositoryImpl favoriteRepository;
    private RecentFilesRepositoryImpl recentFilesRepository;
    private boolean lastKnownFullAccess = false;
    private boolean updatingFilterChips = false;
    private ChipGroup chipGroupFilters;
    private EditText etSearchInput;
    private String lastDisplayedDirKey = "";

    private final ActivityResultLauncher<Intent> openTreeLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                    Uri treeUri = result.getData().getData();
                    if (treeUri != null && getContext() != null) {
                        StorageAccessManager storageManager = new StorageAccessManager(getContext());
                        storageManager.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                        viewModel.openTreeRoot(treeUri);
                        renderStorageVolumeChips();
                    }
                }
            }
    );

    public static FileBrowserFragment newInstance(FileBrowserMode mode, String requestKey,
                                                  @Nullable String initialDir,
                                                  @Nullable String proposedFilename) {
        return newInstance(mode, requestKey, initialDir, proposedFilename, false);
    }

    public static FileBrowserFragment newInstance(FileBrowserMode mode, String requestKey,
                                                  @Nullable String initialDir,
                                                  @Nullable String proposedFilename,
                                                  boolean blockEncrypted) {
        FileBrowserFragment fragment = new FileBrowserFragment();
        Bundle args = new Bundle();
        args.putString(ARG_BROWSER_MODE, mode != null ? mode.name() : FileBrowserMode.BROWSE.name());
        args.putString(ARG_REQUEST_KEY, requestKey != null ? requestKey : "");
        args.putBoolean(ARG_BLOCK_ENCRYPTED, blockEncrypted);
        if (initialDir != null && !initialDir.isEmpty()) {
            args.putString(ARG_INITIAL_DIR, initialDir);
        }
        if (proposedFilename != null && !proposedFilename.isEmpty()) {
            args.putString(ARG_PROPOSED_FILENAME, proposedFilename);
        }
        fragment.setArguments(args);
        return fragment;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_file_browser, container, false);
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        readModeArguments();
        lockedItemsStore = new LockedItemsStore(requireContext());
    }

    private void readModeArguments() {
        Bundle args = getArguments();
        if (args == null) {
            browserMode = FileBrowserMode.BROWSE;
            requestKey = "";
            proposedOutputFilename = "";
            blockEncryptedFiles = false;
            return;
        }
        String modeName = args.getString(ARG_BROWSER_MODE, FileBrowserMode.BROWSE.name());
        try {
            browserMode = FileBrowserMode.valueOf(modeName);
        } catch (IllegalArgumentException e) {
            browserMode = FileBrowserMode.BROWSE;
        }
        requestKey = args.getString(ARG_REQUEST_KEY, "");
        proposedOutputFilename = args.getString(ARG_PROPOSED_FILENAME, "");
        blockEncryptedFiles = args.getBoolean(ARG_BLOCK_ENCRYPTED, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        initRepositories();
        initViews(view);
        setupRecyclerView();
        configureUiForMode();

        viewModel = new ViewModelProvider(this).get(FileBrowserViewModel.class);
        configureViewModelForMode();
        observeViewModel();

        setupListeners(view);

        requireActivity().getOnBackPressedDispatcher().addCallback(getViewLifecycleOwner(), new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                handleBackNavigation(this);
            }
        });

        lastKnownFullAccess = getContext() != null && PermissionManager.hasFullFileAccess(getContext());
        renderStorageVolumeChips();
        updatePermissionBanner(null);

        Bundle args = getArguments();
        if (args != null && args.containsKey(ARG_INITIAL_DIR)) {
            String path = args.getString(ARG_INITIAL_DIR);
            if (path != null && !path.isEmpty()) {
                File dir = new File(path);
                if (dir.exists() && dir.isDirectory()) {
                    viewModel.loadDirectoryAsVolume(dir);
                } else {
                    Toast.makeText(getContext(), "Requested folder is unavailable. Opening Internal Storage.", Toast.LENGTH_SHORT).show();
                    viewModel.loadDefaultMediaFiles();
                }
            } else {
                viewModel.loadDefaultMediaFiles();
            }
        } else {
            viewModel.loadDefaultMediaFiles();
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (getContext() == null || viewModel == null) return;
        boolean currentFullAccess = PermissionManager.hasFullFileAccess(getContext());
        renderStorageVolumeChips();
        if (currentFullAccess != lastKnownFullAccess) {
            lastKnownFullAccess = currentFullAccess;
            viewModel.reloadCurrentFolder();
        } else {
            updatePermissionBanner(viewModel.getRestrictionState().getValue());
        }
    }

    private void handleBackNavigation(OnBackPressedCallback callback) {
        if (viewModel != null && viewModel.canNavigateUp()) {
            viewModel.navigateUp();
            return;
        }
        if (isSelectionMode()) {
            cancelSelectionAndClose();
            return;
        }
        if (callback != null) {
            callback.setEnabled(false);
        }
        requireActivity().getOnBackPressedDispatcher().onBackPressed();
        if (callback != null && isAdded()) {
            callback.setEnabled(true);
        }
    }

    private boolean isSelectionMode() {
        return browserMode == FileBrowserMode.SOURCE_FILE_SELECTION
                || browserMode == FileBrowserMode.MULTI_FILE_SELECTION
                || browserMode == FileBrowserMode.DESTINATION_FOLDER_SELECTION;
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
        layoutFilterChips = view.findViewById(R.id.layout_filter_chips);
        btnOpenTree = view.findViewById(R.id.btn_open_tree);
        btnSortFilter = view.findViewById(R.id.btn_sort_filter);
        fabCreateFolder = view.findViewById(R.id.fab_create_folder);
        layoutBreadcrumbs = view.findViewById(R.id.layout_breadcrumbs);
        scrollBreadcrumbs = view.findViewById(R.id.scroll_breadcrumbs);
        layoutStorageVolumes = view.findViewById(R.id.layout_storage_volumes);

        layoutPermissionBanner = view.findViewById(R.id.layout_permission_banner);
        tvPermissionBannerText = view.findViewById(R.id.tv_permission_banner_text);
        btnGrantAllFiles = view.findViewById(R.id.btn_grant_all_files);
        btnBannerSaf = view.findViewById(R.id.btn_banner_saf);

        layoutPickerBar = view.findViewById(R.id.layout_picker_bar);
        tvPickerTitle = view.findViewById(R.id.tv_picker_title);
        tvPickerSubtitle = view.findViewById(R.id.tv_picker_subtitle);
        btnPickerCancel = view.findViewById(R.id.btn_picker_cancel);
        btnPickerConfirm = view.findViewById(R.id.btn_picker_confirm);

        if (layoutEmpty != null) {
            TextView tvSub = layoutEmpty.findViewById(R.id.tv_empty_subtitle);
            if (isSelectionMode()) {
                if (tvSub != null) {
                    tvSub.setText("This folder is empty or access is restricted.");
                }
                layoutEmpty.setOnClickListener(null);
            } else {
                layoutEmpty.setOnClickListener(v -> launchOpenTree());
                if (tvSub != null) {
                    tvSub.setText("This folder is empty. Tap here to open a folder via System File Picker.");
                }
            }
        }
    }

    private void setupRecyclerView() {
        fileAdapter = new FileAdapter(this);
        rvFiles.setLayoutManager(new LinearLayoutManager(getContext()));
        rvFiles.setAdapter(fileAdapter);
        rvFiles.setHasFixedSize(true);
        rvFiles.setItemViewCacheSize(20);
    }

    private void configureUiForMode() {
        if (browserMode == FileBrowserMode.SOURCE_FILE_SELECTION) {
            if (toolbar != null) {
                toolbar.setNavigationIcon(R.drawable.ic_arrow_back);
                toolbar.setTitle("Select File");
            }
            if (layoutFilterChips != null) layoutFilterChips.setVisibility(View.GONE);
            if (btnOpenTree != null) btnOpenTree.setVisibility(View.GONE);
            if (fabCreateFolder != null) fabCreateFolder.setVisibility(View.GONE);
            if (layoutPickerBar != null) layoutPickerBar.setVisibility(View.VISIBLE);
            if (btnPickerConfirm != null) {
                btnPickerConfirm.setText("Select File");
                btnPickerConfirm.setEnabled(false);
            }
            if (tvPickerTitle != null) tvPickerTitle.setText("No file selected");
            if (tvPickerSubtitle != null) tvPickerSubtitle.setText("Tap a single file to select it");
            fileAdapter.setSingleSelectMode(true);
            fileAdapter.setMultiFileSelectMode(false);
            fileAdapter.setShowMoreButton(false);
            fileAdapter.setDimFiles(false);
        } else if (browserMode == FileBrowserMode.MULTI_FILE_SELECTION) {
            if (toolbar != null) {
                toolbar.setNavigationIcon(R.drawable.ic_arrow_back);
                toolbar.setTitle("Select Files");
            }
            if (layoutFilterChips != null) layoutFilterChips.setVisibility(View.GONE);
            if (btnOpenTree != null) btnOpenTree.setVisibility(View.GONE);
            if (fabCreateFolder != null) fabCreateFolder.setVisibility(View.GONE);
            if (layoutPickerBar != null) layoutPickerBar.setVisibility(View.VISIBLE);
            if (btnPickerConfirm != null) {
                btnPickerConfirm.setText("Select Files");
                btnPickerConfirm.setEnabled(false);
            }
            if (tvPickerTitle != null) tvPickerTitle.setText("No files selected");
            if (tvPickerSubtitle != null) {
                tvPickerSubtitle.setText("Tap the box next to one or more files to select them");
            }
            fileAdapter.setSingleSelectMode(false);
            fileAdapter.setMultiFileSelectMode(true);
            fileAdapter.setShowMoreButton(false);
            fileAdapter.setDimFiles(false);
        } else if (browserMode == FileBrowserMode.DESTINATION_FOLDER_SELECTION) {
            if (toolbar != null) {
                toolbar.setNavigationIcon(R.drawable.ic_arrow_back);
                toolbar.setTitle("Select Destination Folder");
            }
            if (layoutFilterChips != null) layoutFilterChips.setVisibility(View.GONE);
            if (btnOpenTree != null) btnOpenTree.setVisibility(View.GONE);
            if (fabCreateFolder != null) fabCreateFolder.setVisibility(View.VISIBLE);
            if (layoutPickerBar != null) layoutPickerBar.setVisibility(View.VISIBLE);
            if (btnPickerConfirm != null) {
                btnPickerConfirm.setText("Select Folder");
                btnPickerConfirm.setEnabled(true);
            }
            updateDestinationPickerBar();
            fileAdapter.setSingleSelectMode(false);
            fileAdapter.setMultiFileSelectMode(false);
            fileAdapter.setShowMoreButton(false);
            fileAdapter.setDimFiles(true);
        } else {
            if (toolbar != null) {
                toolbar.setNavigationIcon(R.drawable.ic_folder);
            }
            if (layoutFilterChips != null) layoutFilterChips.setVisibility(View.VISIBLE);
            if (btnOpenTree != null) btnOpenTree.setVisibility(View.VISIBLE);
            if (fabCreateFolder != null) fabCreateFolder.setVisibility(View.VISIBLE);
            if (layoutPickerBar != null) layoutPickerBar.setVisibility(View.GONE);
            fileAdapter.setSingleSelectMode(false);
            fileAdapter.setMultiFileSelectMode(false);
            fileAdapter.setShowMoreButton(true);
            fileAdapter.setDimFiles(false);
        }
    }

    private void configureViewModelForMode() {
        if (browserMode == FileBrowserMode.SOURCE_FILE_SELECTION) {
            viewModel.setForceShowAllFiles(true);
            viewModel.setSingleSelectionMode(true);
            viewModel.setMultiFileSelectionMode(false);
        } else if (browserMode == FileBrowserMode.MULTI_FILE_SELECTION) {
            viewModel.setForceShowAllFiles(true);
            viewModel.setSingleSelectionMode(false);
            viewModel.setMultiFileSelectionMode(true);
        } else if (browserMode == FileBrowserMode.DESTINATION_FOLDER_SELECTION) {
            viewModel.setForceShowAllFiles(true);
            viewModel.setSingleSelectionMode(false);
            viewModel.setMultiFileSelectionMode(false);
        } else {
            viewModel.setForceShowAllFiles(false);
            viewModel.setSingleSelectionMode(false);
            viewModel.setMultiFileSelectionMode(false);
        }
    }

    private void setupListeners(View view) {
        if (toolbar != null) {
            toolbar.setNavigationOnClickListener(v -> {
                if (viewModel.canNavigateUp()) {
                    viewModel.navigateUp();
                } else if (isSelectionMode()) {
                    cancelSelectionAndClose();
                }
            });
        }

        ImageButton btnToggleView = view.findViewById(R.id.btn_toggle_view);
        ImageButton btnStorageVolume = view.findViewById(R.id.btn_select_storage_volume);

        if (btnToggleView != null) {
            btnToggleView.setOnClickListener(v -> viewModel.toggleViewMode());
        }

        if (btnSortFilter != null) {
            btnSortFilter.setOnClickListener(this::showSortFilterMenu);
        }

        if (btnOpenTree != null && !isSelectionMode()) {
            btnOpenTree.setOnClickListener(v -> launchOpenTree());
        }

        if (btnStorageVolume != null) {
            btnStorageVolume.setOnClickListener(v -> showStorageVolumePicker());
        }

        if (fabCreateFolder != null) {
            fabCreateFolder.setOnClickListener(v -> promptCreateFolder());
        }

        if (btnPickerCancel != null) {
            btnPickerCancel.setOnClickListener(v -> cancelSelectionAndClose());
        }

        if (btnPickerConfirm != null) {
            btnPickerConfirm.setOnClickListener(v -> confirmCurrentSelection());
        }

        if (swipeRefresh != null) {
            swipeRefresh.setOnRefreshListener(() -> {
                renderStorageVolumeChips();
                viewModel.reloadCurrentFolder();
            });
        }

        if (btnGrantAllFiles != null) {
            btnGrantAllFiles.setOnClickListener(v -> promptAllFilesAccess());
        }

        if (btnBannerSaf != null) {
            btnBannerSaf.setOnClickListener(v -> launchOpenTree());
        }

        chipGroupFilters = view.findViewById(R.id.chip_group_filters);
        if (chipGroupFilters != null && !isSelectionMode()) {
            chipGroupFilters.setOnCheckedChangeListener((group, checkedId) -> {
                if (updatingFilterChips) return;
                if (checkedId == R.id.chip_filter_folders) viewModel.setFilter(FileFilter.FOLDERS);
                else if (checkedId == R.id.chip_filter_images) viewModel.setFilter(FileFilter.IMAGES);
                else if (checkedId == R.id.chip_filter_videos) viewModel.setFilter(FileFilter.VIDEOS);
                else if (checkedId == R.id.chip_filter_documents) viewModel.setFilter(FileFilter.DOCUMENTS);
                else if (checkedId == R.id.chip_filter_audio) viewModel.setFilter(FileFilter.AUDIO);
                else if (checkedId == R.id.chip_filter_large) viewModel.setFilter(FileFilter.LARGE_FILES);
                else viewModel.setFilter(FileFilter.ALL);
            });
        }

        etSearchInput = view.findViewById(R.id.et_search_input);
        if (etSearchInput != null) {
            etSearchInput.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    viewModel.setSearchQuery(s != null ? s.toString() : "");
                }
                @Override public void afterTextChanged(Editable s) {}
            });
        }

        View btnBatchCancel = view.findViewById(R.id.btn_batch_cancel);
        if (btnBatchCancel != null) {
            btnBatchCancel.setOnClickListener(v -> viewModel.clearSelection());
        }

        View btnBatchDelete = view.findViewById(R.id.btn_batch_delete);
        if (btnBatchDelete != null) {
            btnBatchDelete.setOnClickListener(v -> confirmBatchDelete());
        }
    }

    private void observeViewModel() {
        viewModel.getFiles().observe(getViewLifecycleOwner(), list -> {
            fileAdapter.setItems(list);
            updateToolbarSubtitleWithCount(list != null ? list.size() : 0);
            updateLoadingAndEmptyState();
        });

        viewModel.getCurrentFilter().observe(getViewLifecycleOwner(), filter -> {
            if (chipGroupFilters == null || filter == null || isSelectionMode()) return;
            int targetId;
            switch (filter) {
                case FOLDERS: targetId = R.id.chip_filter_folders; break;
                case IMAGES: targetId = R.id.chip_filter_images; break;
                case VIDEOS: targetId = R.id.chip_filter_videos; break;
                case DOCUMENTS: targetId = R.id.chip_filter_documents; break;
                case AUDIO: targetId = R.id.chip_filter_audio; break;
                case LARGE_FILES: targetId = R.id.chip_filter_large; break;
                default: targetId = R.id.chip_filter_all; break;
            }
            if (chipGroupFilters.getCheckedChipId() != targetId) {
                updatingFilterChips = true;
                chipGroupFilters.check(targetId);
                updatingFilterChips = false;
            }
        });

        viewModel.getCurrentFolderName().observe(getViewLifecycleOwner(), name -> {
            if (toolbar != null && name != null) {
                if (browserMode == FileBrowserMode.SOURCE_FILE_SELECTION) {
                    toolbar.setTitle("Select File");
                    toolbar.setSubtitle(name);
                } else if (browserMode == FileBrowserMode.DESTINATION_FOLDER_SELECTION) {
                    toolbar.setTitle("Select Destination Folder");
                    toolbar.setSubtitle(name);
                } else {
                    toolbar.setTitle(name);
                }
            }
            if (browserMode == FileBrowserMode.DESTINATION_FOLDER_SELECTION) {
                updateDestinationPickerBar();
            }
        });

        viewModel.getCurrentFolderUri().observe(getViewLifecycleOwner(), uri -> {
            String key = uri != null ? uri.toString() : "";
            if (!key.equals(lastDisplayedDirKey)) {
                lastDisplayedDirKey = key;
                if (rvFiles != null) rvFiles.scrollToPosition(0);
                if (etSearchInput != null) etSearchInput.clearFocus();
            }
            List<FileItem> current = viewModel.getFiles().getValue();
            updateToolbarSubtitleWithCount(current != null ? current.size() : 0);
            if (browserMode == FileBrowserMode.DESTINATION_FOLDER_SELECTION) {
                updateDestinationPickerBar();
            }
        });

        viewModel.getCurrentDirectory().observe(getViewLifecycleOwner(), dir -> {
            renderBreadcrumbs();
            if (browserMode == FileBrowserMode.DESTINATION_FOLDER_SELECTION) {
                updateDestinationPickerBar();
            }
        });

        viewModel.getSafBreadcrumbVersion().observe(getViewLifecycleOwner(), v -> renderBreadcrumbs());

        viewModel.getRestrictionState().observe(getViewLifecycleOwner(), state -> {
            updatePermissionBanner(state);
            updateLoadingAndEmptyState();
        });

        viewModel.getIsLoading().observe(getViewLifecycleOwner(), loading -> {
            if (swipeRefresh != null && !Boolean.TRUE.equals(loading)) {
                swipeRefresh.setRefreshing(false);
            }
            updateLoadingAndEmptyState();
        });

        viewModel.getIsGridView().observe(getViewLifecycleOwner(), isGrid -> {
            boolean grid = Boolean.TRUE.equals(isGrid);
            fileAdapter.setGridView(grid);
            rvFiles.setLayoutManager(grid ? new GridLayoutManager(getContext(), 2) : new LinearLayoutManager(getContext()));
        });

        viewModel.getIsMultiSelectMode().observe(getViewLifecycleOwner(), multiSelect -> {
            if (isSelectionMode()) return;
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

        viewModel.getSingleSelectedFile().observe(getViewLifecycleOwner(), selected -> {
            if (browserMode != FileBrowserMode.SOURCE_FILE_SELECTION) return;
            if (selected != null && !selected.isDirectory()) {
                if (tvPickerTitle != null) tvPickerTitle.setText(selected.getName());
                if (tvPickerSubtitle != null) {
                    String loc = selected.getPath() != null && !selected.getPath().isEmpty()
                            ? selected.getPath()
                            : (selected.getUri() != null ? selected.getUri().toString() : "");
                    tvPickerSubtitle.setText(loc);
                }
                if (btnPickerConfirm != null) btnPickerConfirm.setEnabled(true);
            } else {
                if (tvPickerTitle != null) tvPickerTitle.setText("No file selected");
                if (tvPickerSubtitle != null) tvPickerSubtitle.setText("Tap a single file to select it");
                if (btnPickerConfirm != null) btnPickerConfirm.setEnabled(false);
            }
        });

        viewModel.getMultiSelectedFiles().observe(getViewLifecycleOwner(), selectedList -> {
            if (browserMode != FileBrowserMode.MULTI_FILE_SELECTION) return;
            int count = selectedList != null ? selectedList.size() : 0;
            if (count > 0) {
                long totalSize = 0L;
                for (FileItem f : selectedList) {
                    totalSize += Math.max(0L, f.getSize());
                }
                if (tvPickerTitle != null) {
                    tvPickerTitle.setText(count == 1 ? "1 file selected" : count + " files selected");
                }
                if (tvPickerSubtitle != null) {
                    tvPickerSubtitle.setText("Total size: " + StorageStatsHelper.formatBytes(totalSize));
                }
                if (btnPickerConfirm != null) {
                    btnPickerConfirm.setText(count == 1 ? "Select File (1)" : "Select Files (" + count + ")");
                    btnPickerConfirm.setEnabled(true);
                }
            } else {
                if (tvPickerTitle != null) tvPickerTitle.setText("No files selected");
                if (tvPickerSubtitle != null) {
                    tvPickerSubtitle.setText("Tap the box next to one or more files to select them");
                }
                if (btnPickerConfirm != null) {
                    btnPickerConfirm.setText("Select Files");
                    btnPickerConfirm.setEnabled(false);
                }
            }
        });

        viewModel.getErrorMessage().observe(getViewLifecycleOwner(), msg -> {
            if (msg != null && !msg.isEmpty() && getContext() != null) {
                Toast.makeText(getContext(), msg, Toast.LENGTH_LONG).show();
                viewModel.clearErrorMessage();
            }
        });
    }

    private void updatePermissionBanner(@Nullable String restrictionState) {
        if (layoutPermissionBanner == null || getContext() == null) return;
        boolean hasFullAccess = PermissionManager.hasFullFileAccess(getContext());

        if (FileBrowserViewModel.RESTRICTION_ANDROID_RESTRICTED_DIR.equals(restrictionState)) {
            layoutPermissionBanner.setVisibility(View.VISIBLE);
            if (tvPermissionBannerText != null) {
                tvPermissionBannerText.setText("Android restricts direct access to Android/data and Android/obb folders. Use Open Picker to select a permitted subfolder.");
            }
            if (btnGrantAllFiles != null) btnGrantAllFiles.setVisibility(View.GONE);
            if (btnBannerSaf != null) btnBannerSaf.setVisibility(isSelectionMode() ? View.GONE : View.VISIBLE);
        } else if (!hasFullAccess || FileBrowserViewModel.RESTRICTION_ALL_FILES_PERMISSION.equals(restrictionState)) {
            layoutPermissionBanner.setVisibility(View.VISIBLE);
            if (tvPermissionBannerText != null) {
                tvPermissionBannerText.setText("All Files Access is required on Android 11+ to display all folders and non-media files in Internal Storage and SD Card.");
            }
            if (btnGrantAllFiles != null) btnGrantAllFiles.setVisibility(View.VISIBLE);
            if (btnBannerSaf != null) btnBannerSaf.setVisibility(isSelectionMode() ? View.GONE : View.VISIBLE);
        } else if (FileBrowserViewModel.RESTRICTION_UNREADABLE.equals(restrictionState)) {
            layoutPermissionBanner.setVisibility(View.VISIBLE);
            if (tvPermissionBannerText != null) {
                tvPermissionBannerText.setText("This location is restricted or read-protected by the system. You can try opening it via the System Folder Picker.");
            }
            if (btnGrantAllFiles != null) btnGrantAllFiles.setVisibility(View.GONE);
            if (btnBannerSaf != null) btnBannerSaf.setVisibility(isSelectionMode() ? View.GONE : View.VISIBLE);
        } else {
            layoutPermissionBanner.setVisibility(View.GONE);
        }
    }

    private void promptAllFilesAccess() {
        if (getContext() == null) return;
        Intent intent = PermissionManager.getManageExternalStorageIntent(getContext());
        if (intent != null) {
            try {
                startActivity(intent);
            } catch (Exception e) {
                Toast.makeText(getContext(), "Unable to open All Files Access settings.", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void renderStorageVolumeChips() {
        if (layoutStorageVolumes == null || getContext() == null || viewModel == null) return;
        layoutStorageVolumes.removeAllViews();

        List<StorageDeviceDetector.StorageDeviceRecord> volumes = viewModel.getAvailableStorageVolumes();
        for (StorageDeviceDetector.StorageDeviceRecord vol : volumes) {
            Chip chip = new Chip(getContext());
            String label = vol.getVolumeName();
            if (!vol.isMounted()) {
                label += " (Unavailable)";
            } else if (vol.getDeviceType() == StorageDeviceDetector.StorageDeviceType.SD_CARD && !label.toLowerCase().contains("sd")) {
                label = "SD Card: " + label;
            }
            chip.setText(label);
            chip.setChipIconResource(R.drawable.ic_storage);
            chip.setCheckable(false);
            chip.setClickable(true);
            chip.setEnsureMinTouchTargetSize(false);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            lp.setMarginEnd(12);
            chip.setLayoutParams(lp);
            chip.setOnClickListener(v -> {
                if (vol.isMounted() && vol.getMountPath().isEmpty() && !isSelectionMode()) {
                    launchOpenTree();
                } else {
                    viewModel.switchStorageVolume(vol);
                }
            });
            layoutStorageVolumes.addView(chip);
        }

        // Also expose persisted SAF tree grants (e.g., SD card root granted via System Folder Picker)
        List<Uri> safTrees = viewModel.getPersistedSafTrees();
        for (Uri treeUri : safTrees) {
            Chip chip = new Chip(getContext());
            String label = "SAF";
            try {
                String docId = android.provider.DocumentsContract.getTreeDocumentId(treeUri);
                label = FileBrowserViewModel.formatTreeDocIdLabel(docId);
            } catch (Exception ignored) {
            }
            chip.setText(label + " (SAF)");
            chip.setChipIconResource(R.drawable.ic_folder);
            chip.setCheckable(false);
            chip.setClickable(true);
            chip.setEnsureMinTouchTargetSize(false);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            lp.setMarginEnd(12);
            chip.setLayoutParams(lp);
            chip.setOnClickListener(v -> viewModel.openTreeRoot(treeUri));
            layoutStorageVolumes.addView(chip);
        }
    }

    private void updateLoadingAndEmptyState() {
        boolean loading = Boolean.TRUE.equals(viewModel.getIsLoading().getValue());
        List<FileItem> list = viewModel.getFiles().getValue();
        boolean isEmpty = (list == null || list.isEmpty());

        if (layoutLoading != null) {
            layoutLoading.setVisibility(loading ? View.VISIBLE : View.GONE);
        }
        if (layoutEmpty != null) {
            layoutEmpty.setVisibility((!loading && isEmpty) ? View.VISIBLE : View.GONE);
            if (!loading && isEmpty) {
                TextView tvTitle = layoutEmpty.findViewById(R.id.tv_empty_title);
                TextView tvSub = layoutEmpty.findViewById(R.id.tv_empty_subtitle);
                String restriction = viewModel.getRestrictionState().getValue();
                if (FileBrowserViewModel.RESTRICTION_ALL_FILES_PERMISSION.equals(restriction)) {
                    if (tvTitle != null) tvTitle.setText("All Files Access Needed");
                    if (tvSub != null) tvSub.setText("Tap 'Grant Access' above to show all folders and files in Internal Storage and SD Card.");
                } else if (FileBrowserViewModel.RESTRICTION_ANDROID_RESTRICTED_DIR.equals(restriction)) {
                    if (tvTitle != null) tvTitle.setText("Restricted by Android");
                    if (tvSub != null) tvSub.setText("Direct access to Android/data and Android/obb is blocked on Android 11+.");
                } else if (FileBrowserViewModel.RESTRICTION_UNREADABLE.equals(restriction)) {
                    if (tvTitle != null) tvTitle.setText("Access Restricted");
                    if (tvSub != null) tvSub.setText("Unable to read this location directly. Tap here to select it via System File Picker.");
                } else {
                    if (tvTitle != null) tvTitle.setText("Folder is Empty");
                    if (tvSub != null) tvSub.setText(isSelectionMode()
                            ? "This folder has no items."
                            : "No files or folders here yet. Tap here to open another folder via System File Picker.");
                }
            }
        }
    }

    private void renderBreadcrumbs() {
        if (layoutBreadcrumbs == null || getContext() == null) return;
        layoutBreadcrumbs.removeAllViews();

        if (viewModel.isSafMode()) {
            List<FileBrowserViewModel.SafBreadcrumb> safCrumbs = viewModel.getSafBreadcrumbs();
            for (int i = 0; i < safCrumbs.size(); i++) {
                final int index = i;
                FileBrowserViewModel.SafBreadcrumb crumb = safCrumbs.get(i);
                if (i > 0) {
                    TextView sep = new TextView(getContext());
                    sep.setText(" > ");
                    sep.setTextColor(ContextCompat.getColor(getContext(), R.color.text_muted));
                    sep.setTextSize(12f);
                    layoutBreadcrumbs.addView(sep);
                }

                TextView tvCrumb = new TextView(getContext());
                tvCrumb.setText(crumb.getDisplayName());
                boolean isLast = (i == safCrumbs.size() - 1);
                tvCrumb.setTextColor(ContextCompat.getColor(
                        getContext(),
                        isLast ? R.color.accent_primary : R.color.text_secondary
                ));
                tvCrumb.setTextSize(13f);
                tvCrumb.setPadding(8, 12, 8, 12);
                if (isLast) {
                    tvCrumb.setTypeface(null, android.graphics.Typeface.BOLD);
                } else {
                    tvCrumb.setOnClickListener(v -> viewModel.navigateToSafBreadcrumb(index));
                }
                layoutBreadcrumbs.addView(tvCrumb);
            }
            if (scrollBreadcrumbs != null) {
                scrollBreadcrumbs.post(() -> scrollBreadcrumbs.fullScroll(View.FOCUS_RIGHT));
            }
            return;
        }

        List<File> crumbs = viewModel.getBreadcrumbs();
        File root = viewModel.getRootDirectory();

        for (int i = 0; i < crumbs.size(); i++) {
            final File crumb = crumbs.get(i);
            String label;
            if (root != null && StorageDeviceDetector.canonicalPathOrRaw(crumb)
                    .equals(StorageDeviceDetector.canonicalPathOrRaw(root))) {
                label = viewModel.getCurrentVolumeLabel();
            } else {
                label = crumb.getName().isEmpty() ? "/" : crumb.getName();
            }

            if (i > 0) {
                TextView sep = new TextView(getContext());
                sep.setText(" > ");
                sep.setTextColor(ContextCompat.getColor(getContext(), R.color.text_muted));
                sep.setTextSize(12f);
                layoutBreadcrumbs.addView(sep);
            }

            TextView tvCrumb = new TextView(getContext());
            tvCrumb.setText(label);
            boolean isLast = (i == crumbs.size() - 1);
            tvCrumb.setTextColor(ContextCompat.getColor(
                    getContext(),
                    isLast ? R.color.accent_primary : R.color.text_secondary
            ));
            tvCrumb.setTextSize(13f);
            tvCrumb.setPadding(8, 12, 8, 12);
            if (isLast) {
                tvCrumb.setTypeface(null, android.graphics.Typeface.BOLD);
            } else {
                tvCrumb.setOnClickListener(v -> viewModel.loadDirectory(crumb));
            }
            layoutBreadcrumbs.addView(tvCrumb);
        }

        if (scrollBreadcrumbs != null) {
            scrollBreadcrumbs.post(() -> scrollBreadcrumbs.fullScroll(View.FOCUS_RIGHT));
        }
    }

    private void updateDestinationPickerBar() {
        if (browserMode != FileBrowserMode.DESTINATION_FOLDER_SELECTION) return;
        String folderName = viewModel != null && viewModel.getCurrentFolderName().getValue() != null
                ? viewModel.getCurrentFolderName().getValue()
                : "Folder";
        Uri uri = viewModel != null ? viewModel.getCurrentFolderUri().getValue() : null;
        String path = uri != null && uri.getPath() != null ? uri.getPath() : folderName;

        if (tvPickerTitle != null) {
            tvPickerTitle.setText("Folder: " + folderName);
        }
        if (tvPickerSubtitle != null) {
            if (proposedOutputFilename != null && !proposedOutputFilename.isEmpty()) {
                tvPickerSubtitle.setText("Output: " + proposedOutputFilename + "\n" + path);
            } else {
                tvPickerSubtitle.setText(path);
            }
        }
    }

    private void showStorageVolumePicker() {
        if (getContext() == null) return;
        List<StorageDeviceDetector.StorageDeviceRecord> volumes = viewModel.getAvailableStorageVolumes();
        if (volumes == null || volumes.isEmpty()) {
            Toast.makeText(getContext(), "No accessible storage volumes found.", Toast.LENGTH_SHORT).show();
            return;
        }

        String[] labels = new String[volumes.size()];
        for (int i = 0; i < volumes.size(); i++) {
            StorageDeviceDetector.StorageDeviceRecord vol = volumes.get(i);
            String status = vol.isBrowseable() ? "Accessible" : vol.getAvailabilityStatus();
            labels[i] = vol.getVolumeName() + " (" + status + ")";
        }

        new MaterialAlertDialogBuilder(getContext())
                .setTitle("Select Storage Location")
                .setItems(labels, (dialog, which) -> {
                    StorageDeviceDetector.StorageDeviceRecord selected = volumes.get(which);
                    if (selected.isMounted() && selected.getMountPath().isEmpty() && !isSelectionMode()) {
                        launchOpenTree();
                    } else {
                        viewModel.switchStorageVolume(selected);
                    }
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private void confirmCurrentSelection() {
        if (getContext() == null) return;

        if (browserMode == FileBrowserMode.SOURCE_FILE_SELECTION) {
            FileItem selected = viewModel.getSingleSelectedFile().getValue();
            if (selected == null) {
                Toast.makeText(getContext(), "Please select a file first.", Toast.LENGTH_SHORT).show();
                return;
            }
            if (selected.isDirectory()) {
                Toast.makeText(getContext(), "Folders cannot be selected. Please choose a single file.", Toast.LENGTH_SHORT).show();
                return;
            }
            Bundle result = new Bundle();
            result.putBoolean(RESULT_CANCELLED, false);
            result.putString(RESULT_SELECTED_URI, selected.getUri() != null ? selected.getUri().toString() : "");
            result.putString(RESULT_SELECTED_PATH, selected.getPath() != null ? selected.getPath() : "");
            result.putString(RESULT_SELECTED_NAME, selected.getName() != null ? selected.getName() : "");
            result.putString(RESULT_SELECTED_LOCATION, resolveParentLocation(selected));
            result.putLong(RESULT_SELECTED_SIZE, selected.getSize());
            result.putString(RESULT_SELECTED_MIME, selected.getMimeType() != null ? selected.getMimeType() : "application/octet-stream");
            result.putBoolean(RESULT_IS_DIRECTORY, false);

            deliverResultAndClose(result);
        } else if (browserMode == FileBrowserMode.MULTI_FILE_SELECTION) {
            List<FileItem> selectedList = viewModel.getMultiSelectedFilesList();
            if (selectedList.isEmpty()) {
                Toast.makeText(getContext(), "Please select at least one file.", Toast.LENGTH_SHORT).show();
                return;
            }
            ArrayList<String> uris = new ArrayList<>();
            ArrayList<String> paths = new ArrayList<>();
            ArrayList<String> names = new ArrayList<>();
            ArrayList<String> locations = new ArrayList<>();
            long[] sizes = new long[selectedList.size()];
            ArrayList<String> mimes = new ArrayList<>();

            for (int i = 0; i < selectedList.size(); i++) {
                FileItem f = selectedList.get(i);
                uris.add(f.getUri() != null ? f.getUri().toString() : "");
                paths.add(f.getPath() != null ? f.getPath() : "");
                names.add(f.getName() != null ? f.getName() : "");
                locations.add(resolveParentLocation(f));
                sizes[i] = f.getSize();
                mimes.add(f.getMimeType() != null ? f.getMimeType() : "application/octet-stream");
            }

            Bundle result = new Bundle();
            result.putBoolean(RESULT_CANCELLED, false);
            result.putStringArrayList(RESULT_SELECTED_URIS, uris);
            result.putStringArrayList(RESULT_SELECTED_PATHS, paths);
            result.putStringArrayList(RESULT_SELECTED_NAMES, names);
            result.putStringArrayList(RESULT_SELECTED_LOCATIONS, locations);
            result.putLongArray(RESULT_SELECTED_SIZES, sizes);
            result.putStringArrayList(RESULT_SELECTED_MIMES, mimes);
            result.putBoolean(RESULT_IS_DIRECTORY, false);

            // Also populate single-file fields from first item for convenience
            result.putString(RESULT_SELECTED_URI, uris.get(0));
            result.putString(RESULT_SELECTED_PATH, paths.get(0));
            result.putString(RESULT_SELECTED_NAME, names.get(0));
            result.putString(RESULT_SELECTED_LOCATION, locations.get(0));
            result.putLong(RESULT_SELECTED_SIZE, sizes[0]);
            result.putString(RESULT_SELECTED_MIME, mimes.get(0));

            deliverResultAndClose(result);
        } else if (browserMode == FileBrowserMode.DESTINATION_FOLDER_SELECTION) {
            File dir = viewModel.getCurrentDirectory().getValue();
            Uri uri = viewModel.getCurrentFolderUri().getValue();
            if (dir != null) {
                if (!dir.exists() || !dir.isDirectory() || !dir.canWrite()) {
                    new MaterialAlertDialogBuilder(getContext())
                            .setTitle("Folder Unavailable")
                            .setMessage("Cannot write to '" + dir.getName() + "'. Please choose another accessible folder.")
                            .setPositiveButton("OK", null)
                            .show();
                    return;
                }
                Bundle result = new Bundle();
                result.putBoolean(RESULT_CANCELLED, false);
                result.putString(RESULT_SELECTED_URI, Uri.fromFile(dir).toString());
                result.putString(RESULT_SELECTED_PATH, dir.getAbsolutePath());
                result.putString(RESULT_SELECTED_NAME, viewModel.getCurrentFolderName().getValue());
                result.putString(RESULT_SELECTED_LOCATION, dir.getAbsolutePath());
                result.putBoolean(RESULT_IS_DIRECTORY, true);

                deliverResultAndClose(result);
            } else if (uri != null) {
                Bundle result = new Bundle();
                result.putBoolean(RESULT_CANCELLED, false);
                result.putString(RESULT_SELECTED_URI, uri.toString());
                result.putString(RESULT_SELECTED_PATH, uri.getPath() != null ? uri.getPath() : "");
                result.putString(RESULT_SELECTED_NAME, viewModel.getCurrentFolderName().getValue());
                result.putString(RESULT_SELECTED_LOCATION, uri.getPath() != null ? uri.getPath() : uri.toString());
                result.putBoolean(RESULT_IS_DIRECTORY, true);

                deliverResultAndClose(result);
            } else {
                Toast.makeText(getContext(), "Please navigate to an accessible folder.", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private String resolveParentLocation(FileItem item) {
        if (item.getPath() != null && !item.getPath().isEmpty()) {
            File parent = new File(item.getPath()).getParentFile();
            if (parent != null) {
                return parent.getAbsolutePath();
            }
        }
        if (item.getParentUri() != null && item.getParentUri().getPath() != null) {
            return item.getParentUri().getPath();
        }
        return viewModel.getCurrentVolumeLabel();
    }

    private void cancelSelectionAndClose() {
        Bundle result = new Bundle();
        result.putBoolean(RESULT_CANCELLED, true);
        deliverResultAndClose(result);
    }

    private void deliverResultAndClose(Bundle result) {
        if (requestKey != null && !requestKey.isEmpty()) {
            getParentFragmentManager().setFragmentResult(requestKey, result);
        }
        getParentFragmentManager().popBackStack();
    }

    private void updateToolbarSubtitleWithCount(int count) {
        if (toolbar == null) return;
        Uri uri = viewModel != null ? viewModel.getCurrentFolderUri().getValue() : null;
        String base;
        if (uri != null && uri.getPath() != null && "file".equalsIgnoreCase(uri.getScheme())) {
            base = uri.getPath();
        } else if (viewModel != null && viewModel.getCurrentFolderName().getValue() != null) {
            base = viewModel.getCurrentFolderName().getValue();
        } else {
            base = "";
        }
        String suffix = count == 1 ? "1 item" : count + " items";
        if (base.isEmpty()) {
            toolbar.setSubtitle(suffix);
        } else {
            toolbar.setSubtitle(base + " • " + suffix);
        }
    }

    private void launchOpenTree() {
        if (isSelectionMode()) return;
        Uri initialUri = null;
        File currentDir = viewModel != null ? viewModel.getCurrentDirectory().getValue() : null;
        if (currentDir != null) {
            String path = StorageDeviceDetector.canonicalPathOrRaw(currentDir).replace('\\', '/');
            int androidIdx = path.indexOf("/Android/");
            if (androidIdx >= 0) {
                String rel = path.substring(androidIdx + 1); // e.g. Android/data
                initialUri = Uri.parse("content://com.android.externalstorage.documents/document/"
                        + Uri.encode("primary:" + rel));
            }
        }
        Intent intent = StorageAccessManager.createOpenDocumentTreeIntent(initialUri);
        openTreeLauncher.launch(intent);
    }

    @Override
    public void onItemClick(FileItem item) {
        if (item == null || getContext() == null) return;

        if (browserMode == FileBrowserMode.SOURCE_FILE_SELECTION) {
            if (item.isDirectory()) {
                navigateIntoDirectory(item);
            } else {
                if (blockEncryptedFiles && FileEncryptionManager.isAlreadyEncryptedFile(getContext(), item.getUri(), item.getName())) {
                    Toast.makeText(getContext(), "'" + item.getName() + "' is already encrypted and cannot be encrypted again.", Toast.LENGTH_LONG).show();
                    return;
                }
                viewModel.selectSingleFile(item);
            }
            return;
        }

        if (browserMode == FileBrowserMode.MULTI_FILE_SELECTION) {
            if (item.isDirectory()) {
                navigateIntoDirectory(item);
            } else {
                if (!item.isSelected() && blockEncryptedFiles
                        && FileEncryptionManager.isAlreadyEncryptedFile(getContext(), item.getUri(), item.getName())) {
                    Toast.makeText(getContext(), "'" + item.getName() + "' is already encrypted and cannot be encrypted again.", Toast.LENGTH_LONG).show();
                    return;
                }
                viewModel.toggleMultiFileSelection(item);
            }
            return;
        }

        if (browserMode == FileBrowserMode.DESTINATION_FOLDER_SELECTION) {
            if (item.isDirectory()) {
                navigateIntoDirectory(item);
            } else {
                Toast.makeText(getContext(), "Open a folder or tap 'Select Folder' to choose this location.", Toast.LENGTH_SHORT).show();
            }
            return;
        }

        // Standard BROWSE mode
        if (Boolean.TRUE.equals(viewModel.getIsMultiSelectMode().getValue())) {
            viewModel.toggleSelection(item);
            return;
        }

        if (lockedItemsStore.isLocked(itemUriString(item), item.getPath())) {
            promptUnlockToOpen(item);
            return;
        }

        if (item.isDirectory()) {
            navigateIntoDirectory(item);
        } else {
            if (recentFilesRepository != null) {
                recentFilesRepository.recordRecentAccess(item, "OPEN");
            }
            boolean success = FileOperationService.openFile(getContext(), item);
            if (!success) {
                Toast.makeText(getContext(), "No compatible app found to open file", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void navigateIntoDirectory(FileItem item) {
        if (item.getPath() != null && !item.getPath().isEmpty()
                && (item.getUri() == null || "file".equalsIgnoreCase(item.getUri().getScheme()))) {
            viewModel.loadDirectory(new File(item.getPath()));
        } else if (item.getUri() != null) {
            viewModel.loadTreeSubfolder(item.getUri(), item.getName());
        }
    }

    @Override
    public void onItemLongClick(FileItem item) {
        if (item == null || getContext() == null) return;

        if (browserMode == FileBrowserMode.SOURCE_FILE_SELECTION) {
            if (item.isDirectory()) {
                Toast.makeText(getContext(), "Folders cannot be selected. Please choose a single file.", Toast.LENGTH_SHORT).show();
            } else {
                if (blockEncryptedFiles && FileEncryptionManager.isAlreadyEncryptedFile(getContext(), item.getUri(), item.getName())) {
                    Toast.makeText(getContext(), "'" + item.getName() + "' is already encrypted and cannot be encrypted again.", Toast.LENGTH_LONG).show();
                    return;
                }
                viewModel.selectSingleFile(item);
            }
            return;
        }

        if (browserMode == FileBrowserMode.MULTI_FILE_SELECTION) {
            if (item.isDirectory()) {
                navigateIntoDirectory(item);
            } else {
                if (!item.isSelected() && blockEncryptedFiles
                        && FileEncryptionManager.isAlreadyEncryptedFile(getContext(), item.getUri(), item.getName())) {
                    Toast.makeText(getContext(), "'" + item.getName() + "' is already encrypted and cannot be encrypted again.", Toast.LENGTH_LONG).show();
                    return;
                }
                viewModel.toggleMultiFileSelection(item);
            }
            return;
        }

        if (browserMode == FileBrowserMode.DESTINATION_FOLDER_SELECTION) {
            if (item.isDirectory()) {
                navigateIntoDirectory(item);
            }
            return;
        }

        viewModel.toggleSelection(item);
    }

    @Override
    public void onMoreClick(FileItem item, View anchorView) {
        if (isSelectionMode() || item == null || anchorView == null || getContext() == null) return;

        PopupMenu popup = new PopupMenu(getContext(), anchorView);
        popup.getMenu().add("Open");
        popup.getMenu().add("Details");
        if (item.getUri() != null) {
            popup.getMenu().add(favoriteRepository.isFavorite(item.getUri().toString()) ? "Remove Favorite" : "Add to Favorites");
        }
        popup.getMenu().add("Rename");
        popup.getMenu().add(lockedItemsStore.isLocked(itemUriString(item), item.getPath()) ? "Unlock" : "Lock");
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
            } else if ("Lock".equals(title)) {
                promptLockItem(item);
            } else if ("Unlock".equals(title)) {
                promptUnlockItem(item);
            } else if ("Delete".equals(title)) {
                confirmDeleteSingle(item);
            }
            return true;
        });

        popup.show();
    }

    private String itemUriString(FileItem item) {
        return item != null && item.getUri() != null ? item.getUri().toString() : "";
    }

    private void promptLockItem(FileItem item) {
        if (!item.isDirectory() && item.getName() != null
                && item.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".fgenc")) {
            Toast.makeText(requireContext(), "This file is already encrypted (.fgenc).", Toast.LENGTH_SHORT).show();
            return;
        }
        View dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_vault_lock, null);
        EditText password = dialogView.findViewById(R.id.et_vault_lock_password);
        EditText confirm = dialogView.findViewById(R.id.et_vault_lock_confirm);
        String msg = item.isDirectory()
                ? "Encrypt all files inside this folder as .fgenc in place and delete the originals?"
                : "Encrypt this file as " + item.getName() + ".fgenc at this location and delete the original?";
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Lock " + item.getName())
                .setView(dialogView)
                .setMessage(msg)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Encrypt & Lock", (d, which) -> {
                    char[] pwd = password.getText().toString().toCharArray();
                    char[] confirmation = confirm.getText().toString().toCharArray();
                    if (pwd.length == 0 || !new String(pwd).equals(new String(confirmation))) {
                        Toast.makeText(requireContext(), "Passwords must match and cannot be empty.", Toast.LENGTH_SHORT).show();
                    } else {
                        String path = item.getPath();
                        if (path == null || path.isEmpty()) {
                            Toast.makeText(requireContext(), "System-wide locking is supported for device storage items; SAF items require a provider that allows move/delete.", Toast.LENGTH_LONG).show();
                        } else {
                            startLockedItemEncryption(item, path, pwd.clone());
                        }
                    }
                    java.util.Arrays.fill(pwd, '\0');
                    java.util.Arrays.fill(confirmation, '\0');
                })
                .show();
    }

    private void startLockedItemEncryption(FileItem item, String path, char[] password) {
        View progressView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_crypto_progress, null);
        android.widget.TextView title = progressView.findViewById(R.id.tv_crypto_progress_title);
        android.widget.TextView phase = progressView.findViewById(R.id.tv_crypto_progress_phase);
        android.widget.TextView message = progressView.findViewById(R.id.tv_crypto_progress_message);
        android.widget.TextView percent = progressView.findViewById(R.id.tv_crypto_progress_percent);
        com.google.android.material.progressindicator.LinearProgressIndicator bar =
                progressView.findViewById(R.id.progress_crypto_dialog);
        title.setText("Securing " + item.getName());
        phase.setText("Preparing");
        message.setText("Encrypting into FileGuard Vault...");
        percent.setText("0%");
        bar.setProgress(0);

        AlertDialog progressDialog = new MaterialAlertDialogBuilder(requireContext())
                .setView(progressView)
                .setCancelable(false)
                .create();
        progressDialog.show();

        java.util.concurrent.Executors.newSingleThreadExecutor().execute(() -> {
            try {
                File originalFile = new File(path);
                PhysicalVaultManager manager = new PhysicalVaultManager(requireContext());
                File encryptedTarget = manager.encryptInPlace(originalFile, password,
                        (progress, stage, detail) -> requireActivity().runOnUiThread(() -> {
                            if (!progressDialog.isShowing()) return;
                            phase.setText(stage);
                            message.setText(detail);
                            percent.setText(progress + "%");
                            bar.setProgress(progress);
                        }));
                String lockedPath = encryptedTarget.getAbsolutePath();
                String lockedUri = android.net.Uri.fromFile(encryptedTarget).toString();
                String lockedName = encryptedTarget.getName();
                if (lockedItemsStore.lock(lockedUri, lockedPath, lockedName, item.isDirectory(), password,
                        lockedPath, path)) {
                    requireActivity().runOnUiThread(() -> {
                        percent.setText("100%");
                        bar.setProgress(100);
                        phase.setText("Complete");
                        message.setText(lockedName + " saved and original deleted");
                        progressDialog.dismiss();
                        Toast.makeText(requireContext(),
                                item.isDirectory()
                                        ? item.getName() + " locked (.fgenc files saved in folder)"
                                        : lockedName + " saved and original deleted",
                                Toast.LENGTH_LONG).show();
                        viewModel.reloadCurrentFolder();
                    });
                } else {
                    throw new IOException("Unable to save vault lock.");
                }
            } catch (Exception e) {
                requireActivity().runOnUiThread(() -> {
                    progressDialog.dismiss();
                    Toast.makeText(requireContext(), "Unable to secure item: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
            } finally {
                java.util.Arrays.fill(password, '\0');
            }
        });
    }

    private void promptUnlockItem(FileItem item) {
        TextInputLayout passwordLayout = new TextInputLayout(requireContext());
        passwordLayout.setEndIconMode(TextInputLayout.END_ICON_PASSWORD_TOGGLE);
        passwordLayout.setHint("Password");
        TextInputEditText password = new TextInputEditText(passwordLayout.getContext());
        password.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        passwordLayout.addView(password);
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Unlock " + item.getName())
                .setView(passwordLayout)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Unlock", (d, which) -> {
                    char[] pwd = password.getText().toString().toCharArray();
                    if (lockedItemsStore.verify(itemUriString(item), item.getPath(), pwd)) {
                        IntrusionCaptureManager.reset(requireContext());
                        LockedItemsStore.LockedItem locked = lockedItemsStore.find(itemUriString(item), item.getPath());
                        if (locked != null && !locked.quarantinePath.isEmpty()) {
                            startLockedItemUnlock(item, locked, pwd.clone(), false);
                        } else {
                            if (locked != null) {
                                lockedItemsStore.remove(locked.uri, locked.path);
                            }
                            viewModel.reloadCurrentFolder();
                            Toast.makeText(requireContext(), item.getName() + " unlocked", Toast.LENGTH_SHORT).show();
                        }
                    } else {
                        Toast.makeText(requireContext(), "Incorrect password", Toast.LENGTH_SHORT).show();
                        IntrusionCaptureManager.handleWrongPassword(requireContext(), item.getName());
                    }
                    java.util.Arrays.fill(pwd, '\0');
                })
                .show();
    }

    private void startLockedItemUnlock(FileItem item, LockedItemsStore.LockedItem locked, char[] password, boolean openAfterUnlock) {
        View progressView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_crypto_progress, null);
        android.widget.TextView title = progressView.findViewById(R.id.tv_crypto_progress_title);
        android.widget.TextView phase = progressView.findViewById(R.id.tv_crypto_progress_phase);
        android.widget.TextView message = progressView.findViewById(R.id.tv_crypto_progress_message);
        android.widget.TextView percent = progressView.findViewById(R.id.tv_crypto_progress_percent);
        com.google.android.material.progressindicator.LinearProgressIndicator bar =
                progressView.findViewById(R.id.progress_crypto_dialog);
        title.setText("Unlocking " + item.getName());
        phase.setText("Preparing");
        message.setText("Decrypting and restoring original file...");
        percent.setText("0%");
        bar.setProgress(0);

        AlertDialog progressDialog = new MaterialAlertDialogBuilder(requireContext())
                .setView(progressView)
                .setCancelable(false)
                .create();
        progressDialog.show();

        java.util.concurrent.Executors.newSingleThreadExecutor().execute(() -> {
            try {
                String restorePath = locked.originalPath;
                if (restorePath == null || restorePath.isEmpty()) restorePath = locked.path;
                File restored = new PhysicalVaultManager(requireContext()).restoreInPlace(
                        new File(locked.quarantinePath),
                        new File(restorePath),
                        password,
                        (progress, stage, detail) -> requireActivity().runOnUiThread(() -> {
                            if (!progressDialog.isShowing()) return;
                            phase.setText(stage);
                            message.setText(detail);
                            percent.setText(progress + "%");
                            bar.setProgress(progress);
                        })
                );
                lockedItemsStore.remove(locked.uri, locked.path);
                requireActivity().runOnUiThread(() -> {
                    percent.setText("100%");
                    bar.setProgress(100);
                    phase.setText("Complete");
                    message.setText(restored.getName() + " unlocked and restored");
                    progressDialog.dismiss();
                    Toast.makeText(requireContext(), restored.getName() + " unlocked", Toast.LENGTH_SHORT).show();
                    viewModel.reloadCurrentFolder();
                    if (openAfterUnlock && !restored.isDirectory()) {
                        FileItem restoredItem = new FileItem(
                                android.net.Uri.fromFile(restored).toString(),
                                restored.getName(),
                                android.net.Uri.fromFile(restored),
                                restored.getParentFile() != null ? android.net.Uri.fromFile(restored.getParentFile()) : null,
                                restored.getAbsolutePath(),
                                restored.length(),
                                FileOperationService.getMimeTypeFromExtension(
                                        com.fileguard.app.services.DashboardStatsCalculator.extractExtension(restored.getName())),
                                restored.lastModified(),
                                false
                        );
                        FileOperationService.openFile(requireContext(), restoredItem);
                    }
                });
            } catch (Exception e) {
                requireActivity().runOnUiThread(() -> {
                    progressDialog.dismiss();
                    Toast.makeText(requireContext(), "Unable to restore item: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
            } finally {
                java.util.Arrays.fill(password, '\0');
            }
        });
    }

    private void promptUnlockToOpen(FileItem item) {
        TextInputLayout passwordLayout = new TextInputLayout(requireContext());
        passwordLayout.setEndIconMode(TextInputLayout.END_ICON_PASSWORD_TOGGLE);
        passwordLayout.setHint("Password");
        TextInputEditText password = new TextInputEditText(passwordLayout.getContext());
        password.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        passwordLayout.addView(password);
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Locked " + (item.isDirectory() ? "Folder" : "File"))
                .setMessage("Enter the password to open " + item.getName())
                .setView(passwordLayout)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Open", (d, which) -> {
                    char[] pwd = password.getText().toString().toCharArray();
                    if (!lockedItemsStore.verify(itemUriString(item), item.getPath(), pwd)) {
                        Toast.makeText(requireContext(), "Incorrect password", Toast.LENGTH_SHORT).show();
                        IntrusionCaptureManager.handleWrongPassword(requireContext(), item.getName());
                    } else if (item.isDirectory()) {
                        IntrusionCaptureManager.reset(requireContext());
                        navigateIntoDirectory(item);
                    } else {
                        IntrusionCaptureManager.reset(requireContext());
                        LockedItemsStore.LockedItem locked = lockedItemsStore.find(itemUriString(item), item.getPath());
                        if (locked != null && !locked.quarantinePath.isEmpty()) {
                            startLockedItemUnlock(item, locked, pwd.clone(), true);
                        } else {
                            FileOperationService.openFile(requireContext(), item);
                        }
                    }
                    java.util.Arrays.fill(pwd, '\0');
                })
                .show();
    }

    private void openEncryptionWorkflow(CryptoOperationMode mode, FileItem item) {
        FileEncryptionFragment fragment = FileEncryptionFragment.newInstance(
                mode,
                item.getUri() != null ? item.getUri().toString() : "",
                item.getPath() != null ? item.getPath() : "",
                item.getName() != null ? item.getName() : "",
                resolveParentLocation(item),
                item.getSize(),
                item.getMimeType() != null ? item.getMimeType() : "application/octet-stream"
        );
        getParentFragmentManager().beginTransaction()
                .replace(R.id.fragment_container, fragment, "FILE_ENCRYPTION")
                .addToBackStack("FILE_ENCRYPTION")
                .commit();
    }

    private void showSortFilterMenu(View anchor) {
        if (anchor == null || getContext() == null) return;
        PopupMenu popup = new PopupMenu(getContext(), anchor);
        popup.getMenu().add("Sort by Name (A-Z)");
        popup.getMenu().add("Sort by Name (Z-A)");
        popup.getMenu().add("Sort by Size (Smallest First)");
        popup.getMenu().add("Sort by Size (Largest First)");
        popup.getMenu().add("Sort by Date Modified");
        if (!isSelectionMode()) {
            popup.getMenu().add("Advanced Search Filters...");
        }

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
        if (getContext() == null) return;

        File currentLocalDir = viewModel.getCurrentDirectory().getValue();
        Uri currentSafUri = viewModel.getCurrentFolderUri().getValue();

        if (currentLocalDir == null && currentSafUri == null) {
            Toast.makeText(getContext(), "Open an accessible folder first.", Toast.LENGTH_SHORT).show();
            return;
        }

        View dialogView = LayoutInflater.from(getContext()).inflate(R.layout.dialog_create_folder, null);
        EditText etFolderName = dialogView.findViewById(R.id.et_folder_name);

        new MaterialAlertDialogBuilder(getContext())
                .setView(dialogView)
                .setPositiveButton("Create", (dialog, which) -> {
                    String folderName = etFolderName != null ? etFolderName.getText().toString() : "";
                    if (folderName.trim().isEmpty()) return;

                    if (currentLocalDir != null) {
                        if (viewModel.createLocalFolder(folderName)) {
                            Toast.makeText(getContext(), "Folder created successfully", Toast.LENGTH_SHORT).show();
                        }
                    } else if (currentSafUri != null && !isSelectionMode()) {
                        Uri newFolder = FileOperationService.createFolder(getContext(), currentSafUri, folderName);
                        if (newFolder != null) {
                            Toast.makeText(getContext(), "Folder created successfully", Toast.LENGTH_SHORT).show();
                            viewModel.reloadCurrentFolder();
                        } else {
                            Toast.makeText(getContext(), "Failed to create folder", Toast.LENGTH_SHORT).show();
                        }
                    }
                })
                .setNegativeButton(R.string.btn_cancel, null)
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
                            viewModel.reloadCurrentFolder();
                        } else {
                            Toast.makeText(getContext(), "Rename failed", Toast.LENGTH_SHORT).show();
                        }
                    }
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private void confirmDeleteSingle(FileItem item) {
        if (getContext() == null || item == null) return;
        new AlertDialog.Builder(getContext())
                .setTitle(item.isDirectory() ? "Move Folder to Recycle Bin" : "Move File to Recycle Bin")
                .setMessage("Are you sure you want to delete '" + item.getName() + "'?")
                .setPositiveButton("Delete", (dialog, which) -> {
                    boolean success;
                    if (item.isDirectory()) {
                        success = RecycleBinService.moveFolderToRecycleBin(
                                getContext(), item.getPath(), item.getName());
                    } else {
                        success = RecycleBinService.moveToRecycleBinDetailed(
                                getContext(), item.getUri(), item.getName(), item.getPath(), item.getSize()).isSuccess();
                    }
                    if (success) {
                        Toast.makeText(getContext(), "Moved to Recycle Bin", Toast.LENGTH_SHORT).show();
                        viewModel.reloadCurrentFolder();
                    } else {
                        Toast.makeText(getContext(), "Failed to move item to Recycle Bin", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(R.string.btn_cancel, null)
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
                        boolean moved;
                        if (f.isDirectory()) {
                            moved = RecycleBinService.moveFolderToRecycleBin(getContext(), f.getPath(), f.getName());
                        } else {
                            moved = RecycleBinService.moveToRecycleBinDetailed(
                                    getContext(), f.getUri(), f.getName(), f.getPath(), f.getSize()).isSuccess();
                        }
                        if (moved) {
                            count++;
                        }
                    }
                    Toast.makeText(getContext(), "Moved " + count + " items to Recycle Bin", Toast.LENGTH_SHORT).show();
                    viewModel.clearSelection();
                    viewModel.reloadCurrentFolder();
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }
}
