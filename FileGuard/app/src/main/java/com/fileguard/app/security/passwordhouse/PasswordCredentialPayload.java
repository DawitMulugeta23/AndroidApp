package com.fileguard.app.security.passwordhouse;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Encrypted payload structure holding username, password, email, website URL,
 * app package name, notes, and dynamic custom fields.
 */
public class PasswordCredentialPayload {

    private String username;
    private String password;
    private String email;
    private String websiteUrl;
    private String appPackageName;
    private String notes;
    private List<PasswordCustomField> customFields;

    public PasswordCredentialPayload(String username, String password, String email,
                                     String websiteUrl, String appPackageName, String notes,
                                     List<PasswordCustomField> customFields) {
        this.username = username != null ? username : "";
        this.password = password != null ? password : "";
        this.email = email != null ? email : "";
        this.websiteUrl = websiteUrl != null ? websiteUrl : "";
        this.appPackageName = appPackageName != null ? appPackageName : "";
        this.notes = notes != null ? notes : "";
        this.customFields = customFields != null ? customFields : new ArrayList<>();
    }

    public String getUsername() {
        return username;
    }

    public String getPassword() {
        return password;
    }

    public String getEmail() {
        return email;
    }

    public String getWebsiteUrl() {
        return websiteUrl;
    }

    public String getAppPackageName() {
        return appPackageName;
    }

    public String getNotes() {
        return notes;
    }

    public List<PasswordCustomField> getCustomFields() {
        return customFields;
    }

    public String toJsonString() {
        try {
            JSONObject json = new JSONObject();
            json.put("username", username);
            json.put("password", password);
            json.put("email", email);
            json.put("websiteUrl", websiteUrl);
            json.put("appPackageName", appPackageName);
            json.put("notes", notes);

            JSONArray array = new JSONArray();
            if (customFields != null) {
                for (PasswordCustomField field : customFields) {
                    if (field != null) {
                        array.put(field.toJsonObject());
                    }
                }
            }
            json.put("customFields", array);
            return json.toString();
        } catch (Exception e) {
            return "{}";
        }
    }

    public static PasswordCredentialPayload fromJsonString(String jsonString) {
        if (jsonString == null || jsonString.isEmpty()) {
            return new PasswordCredentialPayload("", "", "", "", "", "", new ArrayList<>());
        }
        try {
            JSONObject json = new JSONObject(jsonString);
            String user = json.optString("username", "");
            String pwd = json.optString("password", "");
            String email = json.optString("email", "");
            String web = json.optString("websiteUrl", "");
            String pkg = json.optString("appPackageName", "");
            String notes = json.optString("notes", "");

            List<PasswordCustomField> fields = new ArrayList<>();
            JSONArray array = json.optJSONArray("customFields");
            if (array != null) {
                for (int i = 0; i < array.length(); i++) {
                    JSONObject obj = array.optJSONObject(i);
                    PasswordCustomField field = PasswordCustomField.fromJsonObject(obj);
                    if (field != null) {
                        fields.add(field);
                    }
                }
            }
            return new PasswordCredentialPayload(user, pwd, email, web, pkg, notes, fields);
        } catch (Exception e) {
            return new PasswordCredentialPayload("", "", "", "", "", "", new ArrayList<>());
        }
    }
}
