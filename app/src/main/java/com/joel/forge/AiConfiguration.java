package com.joel.forge;

import org.json.*;

/** Firebase client identity only. No Gemini API key or service-account credential belongs here. */
final class AiConfiguration {
  final String projectId, projectNumber, appId, apiKey;

  private AiConfiguration(String projectId, String projectNumber, String appId, String apiKey) {
    this.projectId = projectId;
    this.projectNumber = projectNumber;
    this.appId = appId;
    this.apiKey = apiKey;
  }

  static AiConfiguration parse(String raw) {
    if (raw == null || raw.length() > 16384)
      throw new IllegalArgumentException("Invalid Firebase client configuration.");
    try {
      JSONObject d = new JSONObject(raw);
      if (!d.optBoolean("configured", true))
        throw new IllegalArgumentException("AI is not configured in this build.");
      if (d.has("private_key")
          || d.has("client_email")
          || "service_account".equals(d.optString("type")))
        throw new IllegalArgumentException(
            "A service-account credential cannot be used in an Android app.");
      String project = d.getString("projectId"),
          number = d.getString("projectNumber"),
          app = d.getString("appId"),
          key = d.getString("apiKey");
      if (!"com.joel.forge".equals(d.optString("packageName"))
          || !project.matches("[a-z][a-z0-9-]{4,62}")
          || !number.matches("[0-9]{6,20}")
          || !app.startsWith("1:" + number + ":android:")
          || !key.matches("AIza[A-Za-z0-9_-]{35}"))
        throw new IllegalArgumentException("Firebase configuration does not match FORGE Android.");
      return new AiConfiguration(project, number, app, key);
    } catch (JSONException e) {
      throw new IllegalArgumentException("Invalid Firebase client configuration.");
    }
  }
}
