package com.fileguard.app.fragments;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.fileguard.app.R;
import com.google.android.material.appbar.MaterialToolbar;

public class FileEncryptionFragment extends BaseFragment {

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_module_placeholder, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        MaterialToolbar toolbar = view.findViewById(R.id.module_toolbar);
        ImageView icon = view.findViewById(R.id.iv_module_icon);
        TextView title = view.findViewById(R.id.tv_module_title);
        TextView desc = view.findViewById(R.id.tv_module_description);

        if (toolbar != null) {
            toolbar.setTitle(R.string.title_file_encryption);
            toolbar.setNavigationIcon(R.drawable.ic_encrypt);
        }
        if (icon != null) icon.setImageResource(R.drawable.ic_encrypt);
        if (title != null) title.setText(R.string.title_file_encryption);
        if (desc != null) desc.setText(R.string.desc_file_encryption);
    }
}
