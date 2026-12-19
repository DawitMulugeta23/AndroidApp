package com.fileguard.app.adapters;

import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.fileguard.app.R;
import com.fileguard.app.security.passwordhouse.PasswordCustomField;
import com.google.android.material.textfield.TextInputEditText;

import java.util.ArrayList;
import java.util.List;

/**
 * RecyclerView Adapter managing dynamic custom field key-value pairs for credentials.
 */
public class CustomFieldsAdapter extends RecyclerView.Adapter<CustomFieldsAdapter.FieldViewHolder> {

    private final List<PasswordCustomField> fields = new ArrayList<>();

    public void setFields(List<PasswordCustomField> newFields) {
        fields.clear();
        if (newFields != null) {
            fields.addAll(newFields);
        }
        notifyDataSetChanged();
    }

    public void addField() {
        fields.add(new PasswordCustomField("", "", false));
        notifyItemInserted(fields.size() - 1);
    }

    public List<PasswordCustomField> getFields() {
        return fields;
    }

    @NonNull
    @Override
    public FieldViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_custom_field, parent, false);
        return new FieldViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull FieldViewHolder holder, int position) {
        holder.bind(fields.get(position), pos -> {
            fields.remove(pos);
            notifyItemRemoved(pos);
            notifyItemRangeChanged(pos, fields.size());
        });
    }

    @Override
    public int getItemCount() {
        return fields.size();
    }

    public static class FieldViewHolder extends RecyclerView.ViewHolder {

        private final TextInputEditText etName;
        private final TextInputEditText etValue;
        private final ImageButton btnRemove;

        public FieldViewHolder(@NonNull View itemView) {
            super(itemView);
            etName = itemView.findViewById(R.id.et_custom_field_name);
            etValue = itemView.findViewById(R.id.et_custom_field_value);
            btnRemove = itemView.findViewById(R.id.btn_remove_custom_field);
        }

        public void bind(PasswordCustomField field, OnRemoveClickListener removeListener) {
            if (field == null) return;

            etName.setText(field.getName());
            etValue.setText(field.getValue());

            etName.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                    field.setName(s != null ? s.toString() : "");
                }

                @Override
                public void afterTextChanged(Editable s) {}
            });

            etValue.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                    field.setValue(s != null ? s.toString() : "");
                }

                @Override
                public void afterTextChanged(Editable s) {}
            });

            btnRemove.setOnClickListener(v -> {
                if (removeListener != null) removeListener.onRemove(getAdapterPosition());
            });
        }

        public interface OnRemoveClickListener {
            void onRemove(int position);
        }
    }
}
