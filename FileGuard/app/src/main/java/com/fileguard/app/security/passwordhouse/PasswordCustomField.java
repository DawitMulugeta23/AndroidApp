package com.fileguard.app.security.passwordhouse;

import org.json.JSONException;
import org.json.JSONObject;

/**
 * Flexible custom field key-value pair supporting sensitive value masking & encryption.
 */
public class PasswordCustomField {

    private String name;
    private String value;
    private boolean isSensitive;

    public PasswordCustomField(String name, String value, boolean isSensitive) {
        this.name = name != null ? name.trim() : "";
        this.value = value != null ? value : "";
        this.isSensitive = isSensitive;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name != null ? name.trim() : "";
    }

    public String getValue() {
        return value;
    }

    public void setValue(String value) {
        this.value = value != null ? value : "";
    }

    public boolean isSensitive() {
        return isSensitive;
    }

    public void setSensitive(boolean sensitive) {
        isSensitive = sensitive;
    }

    public JSONObject toJsonObject() throws JSONException {
        JSONObject json = new JSONObject();
        json.put("name", name);
        json.put("value", value);
        json.put("isSensitive", isSensitive);
        return json;
    }

    public static PasswordCustomField fromJsonObject(JSONObject json) throws JSONException {
        if (json == null) return null;
        String name = json.optString("name", "");
        String val = json.optString("value", "");
        boolean sensitive = json.optBoolean("isSensitive", false);
        return new PasswordCustomField(name, val, sensitive);
    }
}
