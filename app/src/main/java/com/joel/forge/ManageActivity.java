package com.joel.forge;

/** Explicit settings access remains usable while bedtime restrictions continue for other apps. */
public class ManageActivity extends MainActivity {
  @Override
  public void onCreate(android.os.Bundle b) {
    getIntent().putExtra("manage", true);
    if (getIntent().getStringExtra("route") == null) getIntent().putExtra("route", "settings");
    super.onCreate(b);
  }
}
