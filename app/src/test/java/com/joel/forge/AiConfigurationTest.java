package com.joel.forge;

import static org.junit.Assert.*;

import org.json.*;
import org.junit.Test;

public class AiConfigurationTest {
  private JSONObject valid() {
    return Engine.obj(
        "projectId",
        "forge-demo",
        "projectNumber",
        "123456789012",
        "appId",
        "1:123456789012:android:example-app-identity",
        "packageName",
        "com.joel.forge",
        "apiKey",
        "AIza" + "x".repeat(35));
  }

  @Test
  public void firebaseClientIdentityParses() {
    AiConfiguration c = AiConfiguration.parse(valid().toString());
    assertEquals("forge-demo", c.projectId);
    assertTrue(c.appId.contains(":android:"));
  }

  @Test(expected = IllegalArgumentException.class)
  public void differentPackageIsRejected() {
    JSONObject d = valid();
    Engine.put(d, "packageName", "com.other.app");
    AiConfiguration.parse(d.toString());
  }

  @Test(expected = IllegalArgumentException.class)
  public void serviceAccountCredentialsAreRejected() {
    JSONObject d = valid();
    Engine.put(d, "private_key", "never-embed-server-credentials");
    AiConfiguration.parse(d.toString());
  }

  @Test(expected = IllegalArgumentException.class)
  public void wrongProjectNumberIsRejected() {
    JSONObject d = valid();
    Engine.put(d, "projectNumber", "123456789");
    AiConfiguration.parse(d.toString());
  }

  @Test(expected = IllegalArgumentException.class)
  public void missingClientKeyIsRejected() {
    JSONObject d = valid();
    d.remove("apiKey");
    AiConfiguration.parse(d.toString());
  }
}
