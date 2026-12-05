package com.joel.forge;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.Build;
import java.time.*;
import org.json.*;

final class Scheduler {
  static final String CHANNEL = "forge_routine";

  static void channels(Context c) {
    NotificationManager m = c.getSystemService(NotificationManager.class);
    NotificationChannel ch =
        new NotificationChannel(
            CHANNEL, "Routine & bedtime reminders", NotificationManager.IMPORTANCE_DEFAULT);
    ch.setDescription("Your scheduled activities, breaks and sleep controls");
    m.createNotificationChannel(ch);
  }

  static boolean exact(Context c) {
    return Build.VERSION.SDK_INT < 31
        || c.getSystemService(AlarmManager.class).canScheduleExactAlarms();
  }

  static void schedule(Context c) {
    schedule(c, false);
  }

  static synchronized void schedule(Context c, boolean force) {
    JSONObject d = Store.read(c);
    long now = System.currentTimeMillis();
    android.content.SharedPreferences prefs = c.getSharedPreferences("forge_alarms", 0);
    JSONObject old = read(prefs, "scheduled"), fresh = new JSONObject();
    String zone = ZoneId.systemDefault().getId();
    boolean precise = exact(c);
    force =
        force
            || !zone.equals(prefs.getString("zone", ""))
            || precise != prefs.getBoolean("exact", false);
    AlarmManager manager = c.getSystemService(AlarmManager.class);
    // Retire the single mutable PendingIntent used before 1.5.
    PendingIntent legacy =
        PendingIntent.getBroadcast(
            c,
            1,
            new Intent(c, ScheduleReceiver.class).setAction("com.joel.forge.BOUNDARY"),
            PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
    if (legacy != null) {
      manager.cancel(legacy);
      legacy.cancel();
    }
    for (AlarmPlan.Event e : AlarmPlan.events(d, now, ZoneId.systemDefault()))
      if (e.at > now) Engine.put(fresh, e.key, e.json());
    JSONObject test = old.optJSONObject("test");
    if (test != null && test.optLong("at") > now) Engine.put(fresh, "test", test);
    for (String key : Engine.keys(old))
      if (force || !same(old.optJSONObject(key), fresh.optJSONObject(key)))
        manager.cancel(pending(c, key, old.optJSONObject(key)));
    for (String key : Engine.keys(fresh)) {
      JSONObject event = fresh.optJSONObject(key);
      if (!force && same(old.optJSONObject(key), event)) continue;
      set(c, event, precise);
    }
    prefs
        .edit()
        .putString("scheduled", fresh.toString())
        .putString("zone", zone)
        .putBoolean("exact", precise)
        .apply();
  }

  static JSONObject read(android.content.SharedPreferences prefs, String key) {
    try {
      return new JSONObject(prefs.getString(key, "{}"));
    } catch (Exception ignored) {
      return new JSONObject();
    }
  }

  static boolean same(JSONObject a, JSONObject b) {
    return a != null
        && b != null
        && a.optLong("at") == b.optLong("at")
        && a.optString("type").equals(b.optString("type"));
  }

  static PendingIntent pending(Context c, String key, JSONObject event) {
    Intent i =
        new Intent(c, ScheduleReceiver.class)
            .setAction("com.joel.forge.BOUNDARY_V2")
            .setData(android.net.Uri.parse("forge://boundary/" + android.net.Uri.encode(key)))
            .putExtra("key", key)
            .putExtra("at", event.optLong("at"))
            .putExtra("type", event.optString("type"));
    return PendingIntent.getBroadcast(
        c, 0, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
  }

  private static void set(Context c, JSONObject event, boolean precise) {
    AlarmManager manager = c.getSystemService(AlarmManager.class);
    PendingIntent pi = pending(c, event.optString("key"), event);
    long at = event.optLong("at");
    try {
      if (precise && event.optString("type").equals("wake")) {
        PendingIntent show =
            PendingIntent.getActivity(
                c,
                702,
                new Intent(c, MainActivity.class)
                    .putExtra("manage", true)
                    .putExtra("route", "timing"),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        manager.setAlarmClock(new AlarmManager.AlarmClockInfo(at, show), pi);
      } else if (precise) manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
      else manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
    } catch (SecurityException denied) {
      manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
    }
  }

  static synchronized JSONObject consume(Context c, Intent intent, long now) {
    String key = intent.getStringExtra("key");
    if (key == null) return null;
    android.content.SharedPreferences prefs = c.getSharedPreferences("forge_alarms", 0);
    JSONObject registered = read(prefs, "scheduled"), event = registered.optJSONObject(key);
    if (event == null
        || event.optLong("at") != intent.getLongExtra("at", -1)
        || !event.optString("type").equals(intent.getStringExtra("type"))) return null;
    registered.remove(key);
    prefs.edit().putString("scheduled", registered.toString()).apply();
    boolean fresh = now >= event.optLong("at") && now - event.optLong("at") <= AlarmPlan.FRESH_MS;
    if (!fresh) return null;
    if (key.equals("test")) {
      prefs.edit().putLong("testDeliveredAt", now).apply();
      return event;
    }
    if (event.optString("type").equals("planner")) return event;
    return AlarmPlan.current(
            Store.read(c),
            key,
            event.optString("type"),
            event.optLong("at"),
            now,
            ZoneId.systemDefault())
        ? event
        : null;
  }

  static void test(Context c) {
    long at = System.currentTimeMillis() + 30000;
    JSONObject event =
        Engine.obj("key", "test", "type", "test", "title", "FORGE timing test", "at", at);
    android.content.SharedPreferences prefs = c.getSharedPreferences("forge_alarms", 0);
    JSONObject registered = read(prefs, "scheduled");
    Engine.put(registered, "test", event);
    prefs.edit().putString("scheduled", registered.toString()).putLong("testAt", at).apply();
    set(c, event, exact(c));
  }

  static void notify(Context c, int id, String title, String message, boolean sleep) {
    channels(c);
    if (Build.VERSION.SDK_INT >= 33
        && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED) return;
    Intent open = new Intent(c, sleep ? SleepActivity.class : MainActivity.class);
    Notification.Builder n =
        new Notification.Builder(c, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(new Notification.BigTextStyle().bigText(message))
            .setAutoCancel(true)
            .setContentIntent(
                PendingIntent.getActivity(
                    c, id, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
    if (id == 77 || id == 78) {
      PendingIntent extend =
          PendingIntent.getBroadcast(
              c,
              78,
              new Intent(c, ActionReceiver.class).setAction("com.joel.forge.EXTEND"),
              PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
      n.addAction(new Notification.Action.Builder(null, "Extend 15 min", extend).build());
    }
    c.getSystemService(NotificationManager.class).notify(id, n.build());
  }

  static void emergencyNotice(Context c) {
    c.getSystemService(NotificationManager.class).cancel(78);
    notify(
        c,
        77,
        "Emergency access · 15 minutes",
        "All FORGE restrictions are paused. You can extend access or resume in the app.",
        false);
  }
}
