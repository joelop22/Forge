package com.joel.forge;

import android.app.*;
import android.app.role.RoleManager;
import android.content.*;
import android.content.pm.*;
import android.os.Build;
import java.util.*;
import org.json.JSONObject;

/** HOME is granted through Android's picker; it is never changed silently. */
final class HomeMode {
  static List<ResolveInfo> launchers(Context c) {
    List<ResolveInfo> out = new ArrayList<>();
    for (ResolveInfo r :
        c.getPackageManager()
            .queryIntentActivities(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0))
      if (r.activityInfo != null
          && !r.activityInfo.packageName.equals(c.getPackageName())
          && r.activityInfo.enabled
          && r.activityInfo.exported) out.add(r);
    return out;
  }

  static boolean isDefault(Context c) {
    return c.getPackageName().equals(Apps.launcher(c));
  }

  static void request(MainActivity a) {
    String current = Apps.launcher(a);
    if (!current.isEmpty() && !current.equals(a.getPackageName()) && !current.equals("android"))
      Store.edit(a, d -> Engine.put(d, "usualHome", current));
    if (Build.VERSION.SDK_INT >= 29) {
      RoleManager roles = a.getSystemService(RoleManager.class);
      if (roles != null && roles.isRoleAvailable(RoleManager.ROLE_HOME)) {
        a.startActivityForResult(roles.createRequestRoleIntent(RoleManager.ROLE_HOME), 501);
        return;
      }
    }
    a.startActivity(new Intent(android.provider.Settings.ACTION_HOME_SETTINGS));
  }

  static Intent usual(Context c, JSONObject d) {
    String name = d.optString("usualHome");
    for (ResolveInfo r : launchers(c))
      if (name.equals(r.activityInfo.packageName))
        return new Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_HOME)
            .setComponent(new ComponentName(r.activityInfo.packageName, r.activityInfo.name))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    return null;
  }

  static void choose(MainActivity a) {
    List<ResolveInfo> homes = launchers(a);
    if (homes.isEmpty()) {
      Ui.toast(a, "No other Home app was found. You can change the default in phone settings.");
      return;
    }
    String[] labels = new String[homes.size()];
    for (int i = 0; i < labels.length; i++)
      labels[i] = homes.get(i).loadLabel(a.getPackageManager()).toString();
    new AlertDialog.Builder(a)
        .setTitle("Your usual home screen")
        .setItems(
            labels,
            (dialog, index) -> {
              Store.edit(
                  a, d -> Engine.put(d, "usualHome", homes.get(index).activityInfo.packageName));
              Ui.toast(a, "Usual home saved");
            })
        .show();
  }

  static void settings(MainActivity a) {
    Ui.sheet(
        a,
        "FORGE Home mode",
        p -> {
          p.addView(
              Ui.bold(
                  a, isDefault(a) ? "FORGE is your Home app" : "Optional Home setup", 21, Ui.TEXT));
          p.addView(
              Ui.text(
                  a,
                  "When you choose FORGE as Home, the Home gesture opens Sleep Mode during sleep"
                      + " hours. Otherwise it opens your chosen usual launcher. Emergency Exit"
                      + " temporarily allows your usual launcher. Android's lock screen, calls and"
                      + " system settings stay available.",
                  14,
                  Ui.MUTED));
          p.addView(Ui.button(a, "Choose FORGE as Home", true, () -> request(a)));
          p.addView(Ui.action(a, "Choose usual home screen", () -> choose(a)));
          p.addView(
              Ui.action(
                  a,
                  "Change Android default Home app",
                  () ->
                      a.startActivity(new Intent(android.provider.Settings.ACTION_HOME_SETTINGS))));
          p.addView(
              Ui.text(
                  a,
                  "This changes your default Home app until you change it back. It is not a kiosk"
                      + " or an Android security lock.",
                  12,
                  Ui.MUTED));
        });
  }
}
