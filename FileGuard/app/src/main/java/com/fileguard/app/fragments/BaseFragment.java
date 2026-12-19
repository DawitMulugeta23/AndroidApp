package com.fileguard.app.fragments;

import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.fileguard.app.utils.AppLogger;

/**
 * Foundational base Fragment for FileGuard presentation components.
 */
public abstract class BaseFragment extends Fragment {

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        AppLogger.d(getClass().getSimpleName(), "onViewCreated");
    }
}
