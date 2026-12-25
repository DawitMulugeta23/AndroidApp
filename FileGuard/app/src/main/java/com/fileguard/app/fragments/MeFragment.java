package com.fileguard.app.fragments;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.ContextCompat;

import com.fileguard.app.FileGuardApplication;
import com.fileguard.app.R;
import com.fileguard.app.activities.MainActivity;
import com.fileguard.app.navigation.NavigationDestination;
import com.fileguard.app.security.AppLockManager;
import com.fileguard.app.security.IntrusionCaptureManager;
import com.fileguard.app.security.SavedPasswordsStore;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

public class MeFragment extends BaseFragment {
    private AppLockManager lockManager;
    private ActivityResultLauncher<String> profilePicker;
    private ActivityResultLauncher<String> cameraPermissionLauncher;
    private ImageView profileImage;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        cameraPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(),
                granted -> {
                    updateCameraPermissionUi(granted);
                    if (!granted && isAdded()) {
                        Toast.makeText(requireContext(),
                                "Camera permission is needed for intrusion capture.",
                                Toast.LENGTH_LONG).show();
                    }
                });
        profilePicker = registerForActivityResult(new ActivityResultContracts.GetContent(),
                uri -> {
                    if (uri != null) {
                        try {
                            requireContext().getContentResolver().takePersistableUriPermission(uri,
                                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        } catch (Exception ignored) {}
                        lockManager.setProfileUri(uri.toString());
                        loadProfile(uri);
                    }
                });
        return inflater.inflate(R.layout.fragment_me, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        lockManager = new AppLockManager(requireContext());
        updateCameraPermissionUi(view,
                ContextCompat.checkSelfPermission(requireContext(), android.Manifest.permission.CAMERA)
                        == android.content.pm.PackageManager.PERMISSION_GRANTED);
        view.findViewById(R.id.btn_me_camera_permission).setOnClickListener(v ->
                cameraPermissionLauncher.launch(android.Manifest.permission.CAMERA));
        if (ContextCompat.checkSelfPermission(requireContext(), android.Manifest.permission.CAMERA)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            cameraPermissionLauncher.launch(android.Manifest.permission.CAMERA);
        }
        profileImage = view.findViewById(R.id.iv_me_profile);
        if (!lockManager.getProfileUri().isEmpty()) loadProfile(Uri.parse(lockManager.getProfileUri()));
        view.findViewById(R.id.btn_me_profile).setOnClickListener(v -> profilePicker.launch("image/*"));

        SharedPreferences appPrefs = requireContext().getSharedPreferences(
                FileGuardApplication.PREF_SETTINGS, Context.MODE_PRIVATE);
        MaterialSwitch dark = view.findViewById(R.id.switch_me_dark);
        dark.setChecked(appPrefs.getBoolean(FileGuardApplication.KEY_DARK_MODE, true));
        dark.setOnCheckedChangeListener((button, checked) -> {
            appPrefs.edit().putBoolean(FileGuardApplication.KEY_DARK_MODE, checked).apply();
            AppCompatDelegate.setDefaultNightMode(checked ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO);
        });

        MaterialSwitch appLock = view.findViewById(R.id.switch_me_app_lock);
        appLock.setChecked(lockManager.isEnabled());
        appLock.setOnCheckedChangeListener((button, checked) -> {
            if (checked && !lockManager.verifyPassword(new char[0]) && !hasCredential("password_hash")) {
                button.setChecked(false);
                promptPassword("Set app lock password", lockManager::setPassword, () -> appLock.setChecked(true));
            } else {
                lockManager.setEnabled(checked);
            }
        });

        view.findViewById(R.id.btn_me_app_password).setOnClickListener(v ->
                promptPassword("Set app lock password", lockManager::setPassword, null));
        view.findViewById(R.id.btn_me_recovery_password).setOnClickListener(v ->
                promptPassword("Set recovery password", lockManager::setRecoveryPassword, null));

        MaterialSwitch biometric = view.findViewById(R.id.switch_me_biometric);
        biometric.setChecked(lockManager.isBiometricEnabled());
        biometric.setOnCheckedChangeListener((button, checked) -> lockManager.setBiometricEnabled(checked));

        MaterialButton autoLock = view.findViewById(R.id.btn_me_auto_lock);
        autoLock.setText("Auto lock: " + autoLockLabel(lockManager.getAutoLockSeconds()));
        autoLock.setOnClickListener(v -> showAutoLockDialog(autoLock));

        view.findViewById(R.id.btn_me_password_save).setOnClickListener(v -> openPasswordSaveWithOwnPassword());
        view.findViewById(R.id.btn_me_recycle).setOnClickListener(v -> navigate(NavigationDestination.RECYCLE_BIN));
    }

    private void openPasswordSaveWithOwnPassword() {
        SavedPasswordsStore store = new SavedPasswordsStore(requireContext());
        if (!store.hasAccessPassword()) {
            promptSetupPasswordSavePassword(store);
            return;
        }
        promptVerifyPasswordSavePassword(store);
    }

    private void promptSetupPasswordSavePassword(SavedPasswordsStore store) {
        android.widget.LinearLayout container = new android.widget.LinearLayout(requireContext());
        container.setOrientation(android.widget.LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        container.setPadding(pad, pad / 2, pad, 0);

        TextInputLayout tilPwd = new TextInputLayout(requireContext());
        tilPwd.setHint("New Password Save password");
        tilPwd.setEndIconMode(TextInputLayout.END_ICON_PASSWORD_TOGGLE);
        TextInputEditText etPwd = new TextInputEditText(tilPwd.getContext());
        etPwd.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        tilPwd.addView(etPwd);

        TextInputLayout tilConfirm = new TextInputLayout(requireContext());
        tilConfirm.setHint("Confirm Password Save password");
        tilConfirm.setEndIconMode(TextInputLayout.END_ICON_PASSWORD_TOGGLE);
        TextInputEditText etConfirm = new TextInputEditText(tilConfirm.getContext());
        etConfirm.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        tilConfirm.addView(etConfirm);

        container.addView(tilPwd);
        container.addView(tilConfirm);

        androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Create Password Save Password")
                .setMessage("Set a dedicated password to protect and reveal your saved passwords.")
                .setView(container)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save & Open", null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            tilPwd.setError(null);
            tilConfirm.setError(null);
            char[] pwd = readEditableChars(etPwd.getText());
            char[] confirm = readEditableChars(etConfirm.getText());
            if (pwd.length < 4) {
                tilPwd.setError("Password must be at least 4 characters");
            } else if (!java.util.Arrays.equals(pwd, confirm)) {
                tilConfirm.setError("Passwords do not match");
            } else if (store.setAccessPassword(pwd)) {
                java.util.Arrays.fill(pwd, '\0');
                java.util.Arrays.fill(confirm, '\0');
                dialog.dismiss();
                Toast.makeText(requireContext(), "Password Save password created", Toast.LENGTH_SHORT).show();
                navigate(NavigationDestination.SAVED_PASSWORDS);
                return;
            } else {
                Toast.makeText(requireContext(), "Unable to save password", Toast.LENGTH_SHORT).show();
            }
            java.util.Arrays.fill(pwd, '\0');
            java.util.Arrays.fill(confirm, '\0');
        }));
        dialog.show();
    }

    private void promptVerifyPasswordSavePassword(SavedPasswordsStore store) {
        TextInputLayout layout = new TextInputLayout(requireContext());
        layout.setHint("Password Save password");
        layout.setEndIconMode(TextInputLayout.END_ICON_PASSWORD_TOGGLE);
        TextInputEditText input = new TextInputEditText(layout.getContext());
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        layout.addView(input);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Unlock Password Save")
                .setMessage("Enter your Password Save password to continue.")
                .setView(layout)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Unlock", (d, w) -> {
                    char[] password = readEditableChars(input.getText());
                    if (store.verifyAccessPassword(password)) {
                        IntrusionCaptureManager.reset(requireContext());
                        navigate(NavigationDestination.SAVED_PASSWORDS);
                    } else {
                        Toast.makeText(requireContext(), "Incorrect password", Toast.LENGTH_SHORT).show();
                        IntrusionCaptureManager.handleWrongPassword(requireContext(), "Password Save");
                    }
                    java.util.Arrays.fill(password, '\0');
                })
                .show();
    }

    private char[] readEditableChars(android.text.Editable editable) {
        char[] chars = new char[editable != null ? editable.length() : 0];
        if (editable != null) {
            editable.getChars(0, editable.length(), chars, 0);
        }
        return chars;
    }

    private void updateCameraPermissionUi(boolean granted) {
        if (getView() == null) return;
        updateCameraPermissionUi(getView(), granted);
    }

    private void updateCameraPermissionUi(View view, boolean granted) {
        android.widget.TextView status = view.findViewById(R.id.tv_me_camera_permission);
        MaterialButton button = view.findViewById(R.id.btn_me_camera_permission);
        if (status != null) {
            status.setText(granted
                    ? "Camera permission is allowed."
                    : "Permission is required for intrusion selfie capture.");
        }
        if (button != null) {
            button.setText(granted ? "Camera allowed" : "Allow camera");
            button.setEnabled(!granted);
        }
    }

    private boolean hasCredential(String key) {
        SharedPreferences prefs = requireContext().getSharedPreferences("fileguard_app_lock", Context.MODE_PRIVATE);
        return !prefs.getString(key, "").isEmpty();
    }

    private void loadProfile(Uri uri) {
        try (android.content.res.AssetFileDescriptor descriptor =
                     requireContext().getContentResolver().openAssetFileDescriptor(uri, "r")) {
            if (descriptor != null) {
                profileImage.setImageBitmap(
                        android.provider.MediaStore.Images.Media.getBitmap(requireContext().getContentResolver(), uri));
            }
        } catch (Exception e) {
            profileImage.setImageResource(R.drawable.ic_face_biometric);
        }
    }

    private void promptPassword(String title, java.util.function.Predicate<char[]> saver, Runnable onSaved) {
        TextInputLayout layout = new TextInputLayout(requireContext());
        layout.setHint(title);
        layout.setEndIconMode(TextInputLayout.END_ICON_PASSWORD_TOGGLE);
        TextInputEditText input = new TextInputEditText(layout.getContext());
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        layout.addView(input);
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(title)
                .setView(layout)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (d, w) -> {
                    char[] password = input.getText().toString().toCharArray();
                    if (password.length == 0 || !saver.test(password)) {
                        Toast.makeText(requireContext(), "Unable to save password", Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(requireContext(), "Password saved", Toast.LENGTH_SHORT).show();
                        if (onSaved != null) onSaved.run();
                    }
                    java.util.Arrays.fill(password, '\0');
                })
                .show();
    }

    private void showAutoLockDialog(MaterialButton button) {
        String[] labels = {"Immediately", "30 seconds", "1 minute", "5 minutes"};
        int[] values = {0, 30, 60, 300};
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Auto lock")
                .setItems(labels, (d, which) -> {
                    lockManager.setAutoLockSeconds(values[which]);
                    button.setText("Auto lock: " + labels[which]);
                })
                .show();
    }

    private String autoLockLabel(int seconds) {
        if (seconds == 0) return "Immediately";
        if (seconds == 30) return "30 seconds";
        if (seconds == 60) return "1 minute";
        return "5 minutes";
    }

    private void navigate(NavigationDestination destination) {
        if (getActivity() instanceof MainActivity) {
            ((MainActivity) getActivity()).getNavigator().navigateTo(destination);
        }
    }
}
