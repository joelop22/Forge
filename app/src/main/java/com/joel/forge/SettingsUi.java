package com.joel.forge;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.widget.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.json.*;

/** Everyday settings are a short menu; permissions and diagnostics have their own screen. */
final class SettingsUi {
  static boolean notifications(MainActivity a) {
    return a.getSystemService(NotificationManager.class).areNotificationsEnabled();
  }

  static void row(MainActivity a, LinearLayout p, String title, String sub, Runnable action) {
    LinearLayout r = Ui.col(a);
    Ui.pad(r, 8, 13, 8, 13);
    r.setMinimumHeight(Ui.dp(a, 64));
    r.addView(Ui.bold(a, title, 17, Ui.TEXT));
    r.addView(Ui.text(a, sub, 12, Ui.MUTED));
    r.setOnClickListener(v -> action.run());
    r.setTag("settings_" + title);
    p.addView(r);
    Ui.line(p);
  }

  static void open(MainActivity a) {
    Ui.sheet(
        a,
        "Settings",
        p -> {
          JSONObject d = Store.read(a);
          LinearLayout status = Ui.glassPanel(a);
          status.addView(
              Ui.bold(
                  a,
                  "Timing · "
                      + (Scheduler.exact(a) && notifications(a) ? "Ready" : "Needs attention"),
                  18,
                  Ui.TEXT));
          status.addView(Ui.text(a, next(d, false), 13, Ui.MUTED));
          status.setOnClickListener(v -> timing(a));
          status.setTag("timing_status");
          Ui.addPanel(p, status);
          row(
              a,
              p,
              "Schedules",
              "Weekdays, holidays and your custom routines",
              () -> ScheduleUi.schedules(a));
          row(a, p, "Meals", "Meal times and food preferences", () -> meals(a));
          row(
              a,
              p,
              "Sleep & allowed apps",
              "Bedtime, available apps and Home mode",
              () -> sleep(a));
          row(a, p, "Reminders", "Advance alerts and lock-screen controls", () -> reminders(a));
          row(a, p, "Appearance", "Light, dark or follow the phone", a::openAppearance);
          p.addView(Ui.action(a, "Advanced", a::openAdvanced));
          p.addView(Ui.text(a, "FORGE 1.5.0", 11, Ui.MUTED));
        });
  }

  static String next(JSONObject d, boolean wakeOnly) {
    long now = System.currentTimeMillis();
    AlarmPlan.Event best = null;
    if (d.optBoolean("reminders", true))
      for (AlarmPlan.Event e : AlarmPlan.events(d, now, ZoneId.systemDefault()))
        if (e.at > now
            && !e.type.equals("refresh")
            && !e.type.equals("planner")
            && (!wakeOnly || e.type.equals("wake"))
            && (best == null || e.at < best.at)) best = e;
    long at = best == null ? Long.MAX_VALUE : best.at;
    String label = best == null ? "" : best.type.equals("wake") ? "Wake-up" : best.title;
    if (!wakeOnly)
      for (ReminderPlan.Event e : ReminderPlan.events(d, now))
        if (e.at > now && e.at < at) {
          at = e.at;
          label = e.title;
        }
    return at == Long.MAX_VALUE
        ? (wakeOnly ? "No wake-up reminder scheduled" : "No upcoming reminders")
        : label
            + " · "
            + Instant.ofEpochMilli(at)
                .atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("EEE, d MMM · h:mm a", Locale.ENGLISH));
  }

  static void meals(MainActivity a) {
    Ui.sheet(
        a,
        "Meals",
        p -> {
          row(a, p, "Meal times", "Breakfast, lunch and dinner", () -> ScheduleUi.mealTimes(a));
          row(
              a,
              p,
              "Food preferences",
              "Food choice, ingredients and cooking time",
              () -> MealUi.preferences(a, LocalDate.now()));
          row(
              a,
              p,
              "Meal planner",
              "Review or choose your meals",
              () -> MealUi.open(a, LocalDate.now()));
        });
  }

  static void sleep(MainActivity a) {
    Ui.sheet(
        a,
        "Sleep & allowed apps",
        p -> {
          JSONObject d = Store.read(a);
          p.addView(
              Ui.bold(
                  a,
                  d.optBoolean("sleepEnabled")
                      ? Engine.time(d.optInt("sleepStart"))
                          + "–"
                          + Engine.time(d.optInt("sleepEnd"))
                      : "Sleep schedule is off",
                  22,
                  Ui.TEXT));
          p.addView(Ui.text(a, next(d, true), 13, Ui.MUTED));
          row(a, p, "Sleep schedule", "Choose bedtime, wake-up and nights", a::openSleepSchedule);
          row(a, p, "Allowed apps", "These apps stay usable during Sleep Mode", a::openSleepApps);
          row(
              a,
              p,
              "FORGE Home mode",
              HomeMode.isDefault(a)
                  ? "Home gesture opens FORGE"
                  : "Optional · requires Android Home selection",
              () -> HomeMode.settings(a));
          row(
              a,
              p,
              "App guard",
              Apps.guardEnabled(a) ? "Enabled" : "Set up app restrictions",
              a::openGuardSetup);
          p.addView(Ui.action(a, "More sleep options", a::openSleepOptions));
          p.addView(
              Ui.text(
                  a,
                  "Calls, keyboard, system settings and Emergency Exit stay available. You can edit"
                      + " these settings without pausing all restrictions.",
                  12,
                  Ui.MUTED));
        });
  }

  static void reminders(MainActivity a) {
    Ui.sheet(
        a,
        "Reminders",
        p -> {
          Ui.toggle(
              p,
              "Enable reminders",
              Store.read(a).optBoolean("reminders", true),
              v -> {
                Store.edit(a, d -> Engine.put(d, "reminders", v));
                if (v) PlannerUi.reminderPermission(a);
              });
          row(
              a,
              p,
              "Activity reminders",
              "Advance notice and lock-screen details",
              () -> ScheduleUi.reminderSettings(a));
          row(
              a,
              p,
              "Timing setup & test",
              "Exact alarms, battery settings and a 30-second test",
              () -> timing(a));
          p.addView(Ui.text(a, next(Store.read(a), false), 13, Ui.MUTED));
        });
  }

  static void timing(MainActivity a) {
    Ui.sheet(
        a,
        "Timing setup",
        p -> {
          JSONObject d = Store.read(a);
          p.addView(
              Ui.bold(
                  a,
                  Scheduler.exact(a) && notifications(a)
                      ? "Ready for precise reminders"
                      : "Setup needs attention",
                  22,
                  Ui.TEXT));
          p.addView(
              Ui.text(
                  a,
                  "Phone time · "
                      + ZonedDateTime.now()
                          .format(
                              DateTimeFormatter.ofPattern("EEE, d MMM · h:mm a z", Locale.ENGLISH)),
                  13,
                  Ui.MUTED));
          p.addView(Ui.text(a, next(d, false), 15, Ui.TEXT));
          p.addView(Ui.text(a, next(d, true), 13, Ui.MUTED));
          row(
              a,
              p,
              "Notifications",
              notifications(a) ? "Allowed" : "Tap to allow",
              () ->
                  a.startActivity(
                      new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                          .putExtra(Settings.EXTRA_APP_PACKAGE, a.getPackageName())));
          row(
              a,
              p,
              "Precise alarms",
              Scheduler.exact(a) ? "Allowed" : "Enable to avoid delayed alarms",
              () -> {
                if (Build.VERSION.SDK_INT >= 31)
                  a.startActivity(
                      new Intent(
                          Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                          Uri.parse("package:" + a.getPackageName())));
                else Ui.toast(a, "Precise alarms are supported.");
              });
          boolean unrestricted =
              a.getSystemService(PowerManager.class)
                  .isIgnoringBatteryOptimizations(a.getPackageName());
          row(
              a,
              p,
              "Background battery",
              unrestricted
                  ? "Battery optimization is off"
                  : "Review background activity in phone settings",
              () ->
                  a.startActivity(
                      new Intent(
                          Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                          Uri.parse("package:" + a.getPackageName()))));
          p.addView(
              Ui.text(
                  a,
                  "On iQOO, allow FORGE to run in the background in its battery settings. Phone"
                      + " restrictions can still delay reminders; this status cannot inspect every"
                      + " Origin OS control.",
                  12,
                  Ui.MUTED));
          TextView test =
              Ui.button(
                  a,
                  "Test reminder in 30 seconds",
                  true,
                  () -> {
                    Scheduler.test(a);
                    Ui.toast(
                        a,
                        "Test set for "
                            + MainActivity.epochTime(System.currentTimeMillis() + 30000)
                            + ". You can lock the phone to check delivery.");
                  });
          test.setTag("test_reminder");
          p.addView(test);
          android.content.SharedPreferences prefs = a.getSharedPreferences("forge_alarms", 0);
          if (prefs.getLong("testAt", 0) > 0)
            p.addView(
                Ui.text(
                    a,
                    "Last test scheduled · " + MainActivity.epochTime(prefs.getLong("testAt", 0)),
                    12,
                    Ui.MUTED));
          if (prefs.getLong("testDeliveredAt", 0) > 0)
            p.addView(
                Ui.text(
                    a,
                    "Last test delivered · "
                        + MainActivity.epochTime(prefs.getLong("testDeliveredAt", 0)),
                    12,
                    Ui.MUTED));
          p.addView(
              Ui.action(
                  a,
                  "Refresh status",
                  () -> {
                    Ui.closeDialogs(a);
                    timing(a);
                  }));
        });
  }
}
