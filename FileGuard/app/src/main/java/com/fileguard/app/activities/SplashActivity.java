package com.fileguard.app.activities;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import androidx.appcompat.app.AppCompatActivity;

import com.fileguard.app.R;

public class SplashActivity extends AppCompatActivity {
    private static final long SPLASH_DURATION_MS = 1800;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_splash);

        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            SharedPreferences preferences = getSharedPreferences("fileguard_startup", MODE_PRIVATE);
            boolean onboardingComplete = preferences.getBoolean("onboarding_complete", false);
            Intent intent = new Intent(this, onboardingComplete ? MainActivity.class : OnboardingActivity.class);
            startActivity(intent);
            finish();
        }, SPLASH_DURATION_MS);
    }
}
