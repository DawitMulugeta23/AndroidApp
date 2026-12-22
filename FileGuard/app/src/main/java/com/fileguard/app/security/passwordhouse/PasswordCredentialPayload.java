package com.fileguard.app.security.passwordhouse;

import java.util.ArrayList;
import java.util.List;

/**
 * Encrypted payload structure holding username, password, email, website URL,
 * app package name, notes, and dynamic custom fields.
 * Includes JVM test-compatible JSON encoding/decoding.
 */
public class PasswordCredentialPayload {

    private final String username;
    private final String password;
    private final String email;
    private final String websiteUrl;
    private final String appPackageName;
    private final String notes;
    private final List<PasswordCustomField> customFields;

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
        StringBuilder sb = new StringBuilder();
        sb.append("{");
        sb.append("\"username\":").append(escapeJson(username)).append(",");
        sb.append("\"password\":").append(escapeJson(password)).append(",");
        sb.append("\"email\":").append(escapeJson(email)).append(",");
        sb.append("\"websiteUrl\":").append(escapeJson(websiteUrl)).append(",");
        sb.append("\"appPackageName\":").append(escapeJson(appPackageName)).append(",");
        sb.append("\"notes\":").append(escapeJson(notes)).append(",");

        sb.append("\"customFields\":[");
        if (customFields != null) {
            for (int i = 0; i < customFields.size(); i++) {
                PasswordCustomField f = customFields.get(i);
                if (f != null) {
                    sb.append("{");
                    sb.append("\"name\":").append(escapeJson(f.getName())).append(",");
                    sb.append("\"value\":").append(escapeJson(f.getValue())).append(",");
                    sb.append("\"isSensitive\":").append(f.isSensitive());
                    sb.append("}");
                    if (i < customFields.size() - 1) sb.append(",");
                }
            }
        }
        sb.append("]");
        sb.append("}");
        return sb.toString();
    }

    public static PasswordCredentialPayload fromJsonString(String jsonString) {
        if (jsonString == null || jsonString.isEmpty()) {
            return new PasswordCredentialPayload("", "", "", "", "", "", new ArrayList<>());
        }

        String user = extractStringField(jsonString, "username");
        String pwd = extractStringField(jsonString, "password");
        String email = extractStringField(jsonString, "email");
        String web = extractStringField(jsonString, "websiteUrl");
        String pkg = extractStringField(jsonString, "appPackageName");
        String notes = extractStringField(jsonString, "notes");

        List<PasswordCustomField> fields = new ArrayList<>();
        int fieldsIdx = jsonString.indexOf("\"customFields\":[");
        if (fieldsIdx != -1) {
            int endIdx = jsonString.indexOf("]", fieldsIdx);
            if (endIdx != -1) {
                String arrayContent = jsonString.substring(fieldsIdx + 15, endIdx);
                String[] objects = arrayContent.split("\\},\\{");
                for (String obj : objects) {
                    String clean = obj.replace("{", "").replace("}", "");
                    if (!clean.trim().isEmpty()) {
                        String fName = extractStringField(clean, "name");
                        String fVal = extractStringField(clean, "value");
                        boolean fSens = clean.contains("\"isSensitive\":true");
                        if (!fName.isEmpty() || !fVal.isEmpty()) {
                            fields.add(new PasswordCustomField(fName, fVal, fSens));
                        }
                    }
                }
            }
        }

        return new PasswordCredentialPayload(user, pwd, email, web, pkg, notes, fields);
    }

    private static String escapeJson(String s) {
        if (s == null) return "\"\"";
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r") + "\"";
    }

    private static String extractStringField(String json, String fieldName) {
        String target = "\"" + fieldName + "\":\"";
        int start = json.indexOf(target);
        if (start == -1) return "";
        start += target.length();

        StringBuilder sb = new StringBuilder();
        boolean escaped = false;
        for (int i = start; i < json.length(); i++) {
            char c = json.charAt(i);
            if (escaped) {
                if (c == 'n') sb.append('\n');
                else if (c == 'r') sb.append('\r');
                else sb.append(c);
                escaped = false;
            } else if (c == '\\') {
                escaped = true;
            } else if (c == '"') {
                break;
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}
