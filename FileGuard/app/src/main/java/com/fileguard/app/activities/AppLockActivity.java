package com.fileguard.app.activities;

import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;

import com.fileguard.app.R;
import com.fileguard.app.security.AppLockManager;
import com.fileguard.app.security.IntrusionCaptureManager;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;

public class AppLockActivity extends AppCompatActivity {
    private AppLockManager lockManager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_app_lock);
        lockManager = new AppLockManager(this);

        TextInputEditText password = findViewById(R.id.et_app_lock_password);
        findViewById(R.id.btn_app_lock_unlock).setOnClickListener(v -> {
            char[] value = password.getText() == null ? new char[0] : password.getText().toString().toCharArray();
            if (lockManager.verifyPassword(value)) {
                java.util.Arrays.fill(value, '\0');
                lockManager.markUnlocked();
                finish();
            } else {
                Toast.makeText(this, "Incorrect password", Toast.LENGTH_SHORT).show();
                IntrusionCaptureManager.handleWrongPassword(this);
            }
        });

        View biometricButton = findViewById(R.id.btn_app_lock_biometric);
        biometricButton.setVisibility(lockManager.isBiometricEnabled() ? View.VISIBLE : View.GONE);
        biometricButton.setOnClickListener(v -> showBiometric());
        findViewById(R.id.btn_app_lock_recovery).setOnClickListener(v -> showRecoveryDialog());
    }

    private void showBiometric() {
        BiometricPrompt.AuthenticationCallback callback = new BiometricPrompt.AuthenticationCallback() {
            @Override
            public void onAuthenticationSucceeded(@NonNull BiometricPrompt.AuthenticationResult result) {
                lockManager.markUnlocked();
                finish();
            }

            @Override
            public void onAuthenticationError(int errorCode, @NonNull CharSequence errString) {
                Toast.makeText(AppLockActivity.this, errString, Toast.LENGTH_SHORT).show();
            }
        };
        BiometricPrompt prompt = new BiometricPrompt(this,
                ContextCompat.getMainExecutor(this), callback);
        prompt.authenticate(new BiometricPrompt.PromptInfo.Builder()
                .setTitle("Unlock FileGuard")
                .setSubtitle("Use your device biometric")
                .setNegativeButtonText("Cancel")
                .build());
    }

    private void showRecoveryDialog() {
        EditText recovery = new EditText(this);
        recovery.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        new MaterialAlertDialogBuilder(this)
                .setTitle("Recovery password")
                .setView(recovery)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Unlock", (dialog, which) -> {
                    char[] value = recovery.getText().toString().toCharArray();
                    if (lockManager.verifyRecoveryPassword(value)) {
                        lockManager.markUnlocked();
                        finish();
                    } else {
                        Toast.makeText(this, "Incorrect recovery password", Toast.LENGTH_SHORT).show();
                        IntrusionCaptureManager.handleWrongPassword(this);
                    }
                    java.util.Arrays.fill(value, '\0');
                })
                .show();
    }
}
