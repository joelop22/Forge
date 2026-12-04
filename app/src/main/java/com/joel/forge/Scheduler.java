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

  static final class Boundary {
    long at = Long.MAX_VALUE;
    String type = "", title = "";

    void offer(long at, String type, String title, long now) {
      if (at > now + 1500 && at < this.at) {
        this.at = at;
        this.type = type;
        this.title = title;
      }
    }
  }

  static void channels(Context c) {
    NotificationManager m = c.getSystemService(NotificationManager.class);
    NotificationChannel ch =
        new NotificationChannel(
            CHANNEL, "Routine & bedtime reminders", NotificationManager.IMPORTANCE_DEFAULT);
    ch.setDescription("Your scheduled activities, breaks and sleep controls");
    m.createNotificationChannel(ch);
  }

  static void schedule(Context c) {
    JSONObject d = Store.read(c);
    if (!d.optBoolean("onboarded")) return;
    long now = System.currentTimeMillis();
    Boundary b = new Boundary();
    ZoneId zone = ZoneId.systemDefault();
    LocalDate today = LocalDate.now();
    b.offer(
        today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(),
        "refresh",
        "A new day",
        now);
    for (int plus = 0; plus <= 1; plus++) {
      LocalDate date = today.plusDays(plus);
      if (d.optBoolean("reminders", true))
        for (JSONObject t : Engine.tasks(d, date))
          if (Engine.actionable(t)) {
            long start =
                date.atStartOfDay(zone).plusMinutes(t.optInt("start")).toInstant().toEpochMilli();
            b.offer(
                start - 300000, "transition", t.optString("title") + " starts in 5 minutes", now);
            b.offer(start, "activity", t.optString("title"), now);
          }
      JSONObject over = Engine.object(d, "sleepOverrides").optJSONObject(date.toString());
      if (d.optBoolean("sleepEnabled") && (Engine.sleepDay(d, date) || over != null)) {
        if (over != null && over.optBoolean("skip")) continue;
        int s =
            over == null ? d.optInt("sleepStart") : over.optInt("start", d.optInt("sleepStart"));
        int e = over == null ? d.optInt("sleepEnd") : over.optInt("end", d.optInt("sleepEnd"));
        long start = date.atStartOfDay(zone).plusMinutes(s).toInstant().toEpochMilli(),
            end =
                date.plusDays(e < s ? 1 : 0)
                    .atStartOfDay(zone)
                    .plusMinutes(e)
                    .toInstant()
                    .toEpochMilli();
        if (d.optBoolean("reminders", true))
          b.offer(start - 900000, "winddown", "Sleep Mode starts in 15 minutes", now);
        b.offer(start, "sleep", "Sleep Mode is active", now);
        b.offer(end, "wake", "Your morning routine is ready", now);
      }
    }
    long[] sleep = Engine.sleepWindow(d, ZonedDateTime.now());
    if (sleep != null) b.offer(sleep[1], "wake", "Your morning routine is ready", now);
    JSONObject f = Engine.object(d, "focus");
    if (f.optBoolean("running"))
      b.offer(
          now + f.optLong("targetMs") - Engine.elapsed(f, now),
          "focusEnd",
          "Your focus session time is complete",
          now);
    b.offer(d.optLong("breakUntil"), "breakEnd", "Your break is over", now);
    JSONObject o = Engine.object(d, "outing");
    b.offer(o.optLong("start"), "outingStart", "Your adjusted outing plan is active", now);
    b.offer(o.optLong("end"), "outingEnd", "Back from your outing? Review what fits now.", now);
    if (d.optLong("overrideUntil") > now) {
      b.offer(
          d.optLong("overrideUntil") - 60000,
          "overrideWarning",
          "Restrictions resume in 1 minute",
          now);
      b.offer(d.optLong("overrideUntil"), "overrideEnd", "FORGE restrictions have resumed", now);
    }
    if (b.at == Long.MAX_VALUE) return;
    Intent intent =
        new Intent(c, ScheduleReceiver.class)
            .setAction("com.joel.forge.BOUNDARY")
            .putExtra("at", b.at)
            .putExtra("type", b.type)
            .putExtra("title", b.title);
    PendingIntent pi =
        PendingIntent.getBroadcast(
            c, 1, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    AlarmManager manager = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
    try {
      if (Build.VERSION.SDK_INT < 31 || manager.canScheduleExactAlarms())
        manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, b.at, pi);
      else manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, b.at, pi);
    } catch (SecurityException e) {
      manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, b.at, pi);
    }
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
