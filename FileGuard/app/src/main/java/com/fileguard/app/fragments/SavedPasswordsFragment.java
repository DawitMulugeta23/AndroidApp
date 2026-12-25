package com.fileguard.app.fragments;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.fileguard.app.R;
import com.fileguard.app.security.IntrusionCaptureManager;
import com.fileguard.app.security.SavedPasswordsStore;
import com.fileguard.app.security.passwordhouse.ClipboardProtectionManager;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.Arrays;
import java.util.List;

/**
 * Screen reached from Me -> Password Save after verifying its dedicated Password Save password.
 * Lets users dynamically save Title + Password entries encrypted with Android Keystore AES-256-GCM,
 * and re-verifies the Password Save password before revealing or copying any saved password.
 */
public class SavedPasswordsFragment extends BaseFragment {

    private SavedPasswordsStore store;
    private TextInputLayout tilTitle;
    private TextInputLayout tilPassword;
    private TextInputEditText etTitle;
    private TextInputEditText etPassword;
    private LinearLayout listContainer;
    private View emptyState;
    private TextView tvCount;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_saved_passwords, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        store = new SavedPasswordsStore(requireContext());

        MaterialToolbar toolbar = view.findViewById(R.id.saved_passwords_toolbar);
        if (toolbar != null) {
            toolbar.setNavigationOnClickListener(v -> getParentFragmentManager().popBackStack());
        }

        tilTitle = view.findViewById(R.id.til_saved_title);
        tilPassword = view.findViewById(R.id.til_saved_password);
        etTitle = view.findViewById(R.id.et_saved_title);
        etPassword = view.findViewById(R.id.et_saved_password);
        listContainer = view.findViewById(R.id.layout_saved_list);
        emptyState = view.findViewById(R.id.layout_saved_empty);
        tvCount = view.findViewById(R.id.tv_saved_count);

        MaterialButton btnSave = view.findViewById(R.id.btn_save_password);
        if (btnSave != null) {
            btnSave.setOnClickListener(v -> handleSave());
        }

        renderEntries();
    }

    private void handleSave() {
        if (tilTitle != null) tilTitle.setError(null);
        if (tilPassword != null) tilPassword.setError(null);

        String title = etTitle != null && etTitle.getText() != null
                ? etTitle.getText().toString().trim()
                : "";
        char[] password = readChars(etPassword);

        if (title.isEmpty()) {
            Arrays.fill(password, '\0');
            if (tilTitle != null) tilTitle.setError("Please enter a title");
            return;
        }
        if (password.length == 0) {
            if (tilPassword != null) tilPassword.setError("Please enter a password");
            return;
        }

        boolean saved = store.saveEntry(title, password);
        Arrays.fill(password, '\0');

        if (saved) {
            if (etTitle != null) etTitle.setText("");
            if (etPassword != null) etPassword.setText("");
            Toast.makeText(requireContext(), "Password saved securely (encrypted)", Toast.LENGTH_SHORT).show();
            renderEntries();
        } else {
            Toast.makeText(requireContext(), "Unable to encrypt and save password", Toast.LENGTH_SHORT).show();
        }
    }

    private void renderEntries() {
        if (listContainer == null || getContext() == null) return;
        listContainer.removeAllViews();

        List<SavedPasswordsStore.SavedPasswordItem> items = store.getAllEntries();
        if (tvCount != null) {
            tvCount.setText(String.valueOf(items.size()));
        }
        if (emptyState != null) {
            emptyState.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
        }

        LayoutInflater inflater = LayoutInflater.from(getContext());
        for (SavedPasswordsStore.SavedPasswordItem item : items) {
            View row = inflater.inflate(R.layout.item_saved_password, listContainer, false);
            TextView tvTitle = row.findViewById(R.id.tv_item_saved_title);
            TextView tvPassword = row.findViewById(R.id.tv_item_saved_password);
            ImageButton btnToggle = row.findViewById(R.id.btn_item_toggle_visibility);
            ImageButton btnDelete = row.findViewById(R.id.btn_item_delete);
            MaterialButton btnCopy = row.findViewById(R.id.btn_item_copy);

            tvTitle.setText(item.title);
            tvPassword.setText("••••••••");

            final boolean[] revealed = new boolean[]{false};
            btnToggle.setOnClickListener(v -> {
                if (revealed[0]) {
                    revealed[0] = false;
                    tvPassword.setText("••••••••");
                    btnToggle.setImageResource(R.drawable.ic_visibility);
                } else {
                    promptPasswordSaveAccess("View Password for " + item.title, item.title, () -> {
                        String decrypted = store.decryptPassword(item);
                        if (decrypted != null) {
                            revealed[0] = true;
                            tvPassword.setText(decrypted);
                            btnToggle.setImageResource(R.drawable.ic_visibility_off);
                        } else {
                            Toast.makeText(getContext(), "Unable to decrypt password", Toast.LENGTH_SHORT).show();
                        }
                    });
                }
            });

            btnCopy.setOnClickListener(v ->
                    promptPasswordSaveAccess("Copy Password for " + item.title, item.title, () -> {
                        String decrypted = store.decryptPassword(item);
                        if (decrypted != null) {
                            ClipboardProtectionManager.copyToClipboard(getContext(), item.title, decrypted);
                            Toast.makeText(getContext(), "Password copied (auto-clears in 30s)", Toast.LENGTH_SHORT).show();
                        } else {
                            Toast.makeText(getContext(), "Unable to decrypt password", Toast.LENGTH_SHORT).show();
                        }
                    }));

            btnDelete.setOnClickListener(v -> new MaterialAlertDialogBuilder(requireContext())
                    .setTitle("Delete Saved Password?")
                    .setMessage("Remove \"" + item.title + "\" permanently?")
                    .setNegativeButton(R.string.btn_cancel, null)
                    .setPositiveButton("Delete", (d, w) -> {
                        store.deleteEntry(item.id);
                        Toast.makeText(getContext(), "Deleted \"" + item.title + "\"", Toast.LENGTH_SHORT).show();
                        renderEntries();
                    })
                    .show());

            listContainer.addView(row);
        }
    }

    private void promptPasswordSaveAccess(String dialogTitle, String targetLabel, Runnable onVerified) {
        if (getContext() == null) return;
        TextInputLayout layout = new TextInputLayout(requireContext());
        layout.setHint("Password Save password");
        layout.setEndIconMode(TextInputLayout.END_ICON_PASSWORD_TOGGLE);
        TextInputEditText input = new TextInputEditText(layout.getContext());
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        layout.addView(input);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(dialogTitle)
                .setMessage("Enter your Password Save password to access the actual password.")
                .setView(layout)
                .setNegativeButton(R.string.btn_cancel, null)
                .setPositiveButton("Verify", (d, w) -> {
                    char[] entered = readChars(input);
                    if (store.verifyAccessPassword(entered)) {
                        IntrusionCaptureManager.reset(requireContext());
                        if (onVerified != null) onVerified.run();
                    } else {
                        Toast.makeText(requireContext(), "Incorrect password", Toast.LENGTH_SHORT).show();
                        IntrusionCaptureManager.handleWrongPassword(requireContext(), "Password Save: " + targetLabel);
                    }
                    Arrays.fill(entered, '\0');
                })
                .show();
    }

    private char[] readChars(TextInputEditText editText) {
        if (editText == null || editText.getText() == null) return new char[0];
        android.text.Editable editable = editText.getText();
        char[] chars = new char[editable.length()];
        editable.getChars(0, editable.length(), chars, 0);
        return chars;
    }
}
