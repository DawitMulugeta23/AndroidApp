package com.fileguard.app.activities;

import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.fileguard.app.R;
import com.google.android.material.button.MaterialButton;

public class OnboardingActivity extends AppCompatActivity {
    private final int[] images = {R.drawable.onboaring1, R.drawable.onboaring2, R.drawable.onboaring3};
    private final int[] titles = {R.string.onboarding_title_1, R.string.onboarding_title_2, R.string.onboarding_title_3};
    private final int[] descriptions = {
            R.string.onboarding_description_1,
            R.string.onboarding_description_2,
            R.string.onboarding_description_3
    };

    private int page;
    private ImageView backgroundView;
    private TextView titleView;
    private TextView descriptionView;
    private LinearLayout dots;
    private MaterialButton previousButton;
    private MaterialButton nextButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_onboarding);

        backgroundView = findViewById(R.id.onboarding_background);
        titleView = findViewById(R.id.onboarding_title);
        descriptionView = findViewById(R.id.onboarding_description);
        dots = findViewById(R.id.onboarding_dots);
        previousButton = findViewById(R.id.button_previous);
        nextButton = findViewById(R.id.button_next);

        findViewById(R.id.button_skip).setOnClickListener(v -> finishOnboarding());
        previousButton.setOnClickListener(v -> {
            if (page > 0) {
                page--;
                renderPage();
            }
        });
        nextButton.setOnClickListener(v -> {
            if (page < images.length - 1) {
                page++;
                renderPage();
            } else {
                finishOnboarding();
            }
        });

        createDots();
        renderPage();
    }

    private void createDots() {
        dots.removeAllViews();
        float density = getResources().getDisplayMetrics().density;
        for (int i = 0; i < images.length; i++) {
            View dot = new View(this);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    (int) (8 * density), (int) (8 * density));
            params.setMargins((int) (5 * density), 0, (int) (5 * density), 0);
            params.gravity = Gravity.CENTER;
            dot.setLayoutParams(params);
            dots.addView(dot);
        }
    }

    private void renderPage() {
        backgroundView.setImageResource(images[page]);
        titleView.setText(titles[page]);
        descriptionView.setText(descriptions[page]);
        previousButton.setEnabled(page > 0);
        previousButton.setAlpha(page > 0 ? 1f : 0.45f);
        nextButton.setText(page == images.length - 1 ? R.string.onboarding_get_started : R.string.onboarding_next);

        float density = getResources().getDisplayMetrics().density;
        for (int i = 0; i < dots.getChildCount(); i++) {
            View dot = dots.getChildAt(i);
            LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) dot.getLayoutParams();
            params.width = (int) ((i == page ? 22 : 8) * density);
            dot.setLayoutParams(params);
            dot.setBackgroundResource(i == page ? R.drawable.onboarding_dot_active : R.drawable.onboarding_dot_inactive);
        }
    }

    private void finishOnboarding() {
        getSharedPreferences("fileguard_startup", MODE_PRIVATE)
                .edit()
                .putBoolean("onboarding_complete", true)
                .apply();
        startActivity(new Intent(this, MainActivity.class));
        finish();
    }
}
