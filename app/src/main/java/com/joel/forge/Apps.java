package com.joel.forge;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.*;
import android.app.usage.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.provider.*;
import android.telecom.TelecomManager;
import android.view.accessibility.AccessibilityManager;
import java.time.*;
import java.util.*;
import org.json.*;

final class Apps {
  static final class App {
    final String pkg, label;
    final Drawable icon;

    App(String p, String l, Drawable i) {
      pkg = p;
      label = l;
      icon = i;
    }
  }

  static List<App> installed(Context c) {
    List<App> out = new ArrayList<>();
    Set<String> seen = new HashSet<>();
    PackageManager pm = c.getPackageManager();
    Intent query = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
    for (ResolveInfo ri : pm.queryIntentActivities(query, 0)) {
      String p = ri.activityInfo.packageName;
      if (p.equals(c.getPackageName()) || !seen.add(p)) continue;
      out.add(new App(p, ri.loadLabel(pm).toString(), ri.loadIcon(pm)));
    }
    out.sort(Comparator.comparing(a -> a.label.toLowerCase(Locale.ROOT)));
    return out;
  }

  static String resolve(Context c, Intent intent) {
    ResolveInfo r =
        c.getPackageManager().resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY);
    return r != null && r.activityInfo != null ? r.activityInfo.packageName : "";
  }

  static Set<String> critical(Context c) {
    Set<String> s =
        new HashSet<>(
            Arrays.asList(
                c.getPackageName(),
                "android",
                "com.android.systemui",
                "com.android.settings",
                "com.android.phone",
                "com.android.server.telecom",
                "com.android.emergency",
                "com.google.android.apps.safetyhub",
                "com.google.android.permissioncontroller",
                "com.android.permissioncontroller",
                "com.android.packageinstaller",
                "com.google.android.packageinstaller",
                "com.android.incallui",
                "com.vivo.permissionmanager",
                "com.vivo.abe"));
    s.add(resolve(c, new Intent(Intent.ACTION_DIAL, Uri.parse("tel:"))));
    s.add(resolve(c, new Intent(AlarmClock.ACTION_SHOW_ALARMS)));
    s.add(resolve(c, new Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI)));
    s.add(resolve(c, new Intent(Settings.ACTION_SETTINGS)));
    String keyboard =
        Settings.Secure.getString(c.getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
    ComponentName ime = keyboard == null ? null : ComponentName.unflattenFromString(keyboard);
    if (ime != null) s.add(ime.getPackageName());
    s.add(
        resolve(
            c,
            new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .setType("application/json")
                .addCategory(Intent.CATEGORY_OPENABLE)));
    try {
      String dialer =
          ((TelecomManager) c.getSystemService(Context.TELECOM_SERVICE)).getDefaultDialerPackage();
      if (dialer != null) s.add(dialer);
    } catch (Exception ignored) {
    }
    s.remove("");
    return s;
  }

  static String launcher(Context c) {
    return resolve(c, new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME));
  }

  static Set<String> allowed(Context c, JSONObject d, boolean focus) {
    Set<String> s = critical(c);
    JSONArray a = Engine.array(d, focus ? "focusAllowed" : "allowed");
    for (int i = 0; i < a.length(); i++) s.add(a.optString(i));
    return s;
  }

  static boolean guardEnabled(Context c) {
    AccessibilityManager am =
        (AccessibilityManager) c.getSystemService(Context.ACCESSIBILITY_SERVICE);
    for (AccessibilityServiceInfo s :
        am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK))
      if (s.getResolveInfo().serviceInfo.packageName.equals(c.getPackageName())) return true;
    return false;
  }

  static boolean usageEnabled(Context c) {
    AppOpsManager ops = (AppOpsManager) c.getSystemService(Context.APP_OPS_SERVICE);
    return ops.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), c.getPackageName())
        == AppOpsManager.MODE_ALLOWED;
  }

  private static long cachedAt;
  private static final Map<String, Long> cache = new HashMap<>();

  static synchronized Map<String, Long> usage(Context c) {
    long now = System.currentTimeMillis();
    if (now - cachedAt < 10000) return new HashMap<>(cache);
    cache.clear();
    cachedAt = now;
    if (!usageEnabled(c)) return new HashMap<>();
    long start = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
    UsageStatsManager us = (UsageStatsManager) c.getSystemService(Context.USAGE_STATS_SERVICE);
    UsageEvents ev = us.queryEvents(start, now);
    if (ev == null) return new HashMap<>();
    Map<String, Long> open = new HashMap<>();
    UsageEvents.Event e = new UsageEvents.Event();
    while (ev.hasNextEvent()) {
      ev.getNextEvent(e);
      String p = e.getPackageName();
      if (e.getEventType() == UsageEvents.Event.ACTIVITY_RESUMED)
        open.putIfAbsent(p, e.getTimeStamp());
      if (e.getEventType() == UsageEvents.Event.ACTIVITY_PAUSED
          || e.getEventType() == UsageEvents.Event.ACTIVITY_STOPPED) {
        Long t = open.remove(p);
        if (t != null) cache.put(p, cache.getOrDefault(p, 0L) + Math.max(0, e.getTimeStamp() - t));
      }
      if (e.getEventType() == UsageEvents.Event.SCREEN_NON_INTERACTIVE) {
        for (Map.Entry<String, Long> x : open.entrySet())
          cache.put(
              x.getKey(),
              cache.getOrDefault(x.getKey(), 0L) + Math.max(0, e.getTimeStamp() - x.getValue()));
        open.clear();
      }
    }
    for (Map.Entry<String, Long> x : open.entrySet())
      cache.put(x.getKey(), cache.getOrDefault(x.getKey(), 0L) + Math.max(0, now - x.getValue()));
    return new HashMap<>(cache);
  }

  static long ruleUsage(Context c, JSONObject r) {
    Map<String, Long> u = usage(c);
    long total = 0;
    JSONArray packages = Engine.array(r, "packages");
    for (int i = 0; i < packages.length(); i++) total += u.getOrDefault(packages.optString(i), 0L);
    return total;
  }

  static String recentForeground(Context c) {
    if (!usageEnabled(c)) return "";
    long now = System.currentTimeMillis();
    String pkg = "";
    try {
      UsageEvents events =
          c.getSystemService(UsageStatsManager.class).queryEvents(now - 10000, now);
      if (events == null) return "";
      UsageEvents.Event e = new UsageEvents.Event();
      while (events.hasNextEvent()) {
        events.getNextEvent(e);
        if (e.getEventType() == UsageEvents.Event.ACTIVITY_RESUMED) pkg = e.getPackageName();
      }
    } catch (RuntimeException ignored) {
    }
    return pkg == null ? "" : pkg;
  }

  static String restriction(Context c, JSONObject d, String pkg) {
    long now = System.currentTimeMillis();
    if (Engine.bypass(d, now) || critical(c).contains(pkg)) return "";
    if (Engine.sleeping(d, ZonedDateTime.now()))
      return allowed(c, d, false).contains(pkg) ? "" : "Sleep Mode";
    JSONObject f = Engine.object(d, "focus");
    if (d.optBoolean("focusBlock") && f.optBoolean("running") && !allowed(c, d, true).contains(pkg))
      return "Focus Mode";
    if (usageEnabled(c)) {
      JSONArray rules = Engine.array(d, "rules");
      for (int i = 0; i < rules.length(); i++) {
        JSONObject r = rules.optJSONObject(i);
        if (!"screen".equals(r.optString("kind"))) continue;
        JSONArray packages = Engine.array(r, "packages");
        boolean found = false;
        for (int k = 0; k < packages.length(); k++)
          if (pkg.equals(packages.optString(k))) found = true;
        if (found && ruleUsage(c, r) >= r.optInt("target") * 60000L) return "Daily app limit";
      }
    }
    return "";
  }

  static void open(Context c, String pkg) {
    Intent i = c.getPackageManager().getLaunchIntentForPackage(pkg);
    if (i == null) {
      Ui.toast(c, "This app is not installed or has no launcher shortcut.");
      return;
    }
    try {
      GuardService.handoff(pkg);
      c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    } catch (Exception e) {
      Ui.toast(c, "Could not open this app.");
    }
  }

  static void phone(Context c) {
    try {
      c.startActivity(new Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    } catch (Exception e) {
      Ui.toast(c, "Open your phone’s dialer from the system.");
    }
  }
}
