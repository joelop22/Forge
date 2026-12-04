package com.joel.forge;

import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.os.Bundle;
import android.widget.RemoteViews;
import java.time.*;
import org.json.JSONObject;

public class ForgeWidget extends AppWidgetProvider {
  @Override
  public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
    for (int id : ids) update(c, m, id, this instanceof CompactWidget);
    Scheduler.schedule(c);
  }

  @Override
  public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle options) {
    update(c, m, id, this instanceof CompactWidget);
  }

  static void refresh(Context c) {
    AppWidgetManager m = AppWidgetManager.getInstance(c);
    for (Class<?> cls : new Class<?>[] {ForgeWidget.class, CompactWidget.class})
      for (int id : m.getAppWidgetIds(new ComponentName(c, cls)))
        update(c, m, id, cls == CompactWidget.class);
  }

  static PendingIntent open(Context c, boolean sleep, int code) {
    return PendingIntent.getActivity(
        c,
        code,
        new Intent(c, sleep ? SleepActivity.class : MainActivity.class),
        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
  }

  static PendingIntent action(Context c, String action, String date, String task, int code) {
    Intent i =
        new Intent(c, ActionReceiver.class)
            .setAction("com.joel.forge." + action)
            .setData(android.net.Uri.parse("forge://widget/" + code + "/" + action + "/" + task))
            .putExtra("date", date)
            .putExtra("taskId", task);
    return PendingIntent.getBroadcast(
        c, code, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
  }

  static void update(Context c, AppWidgetManager m, int id, boolean compact) {
    JSONObject d = Store.read(c);
    long now = System.currentTimeMillis();
    RemoteViews v =
        new RemoteViews(
            c.getPackageName(), compact ? R.layout.widget_compact : R.layout.widget_main);
    String mode = "FORGE",
        title = "Your day, with direction",
        subtitle = "Tap to review today",
        primary = "Open",
        secondary = "Schedule";
    PendingIntent p = open(c, false, id * 10), s = p, root = p;
    if (!d.optBoolean("onboarded")) {
      title = "Set up your routine";
      subtitle = "No account needed";
    } else if (Engine.bypass(d, now)) {
      mode = "EMERGENCY ACCESS";
      title = "Restrictions paused";
      subtitle = "Until " + MainActivity.epochTime(d.optLong("overrideUntil"));
      primary = "Resume";
      secondary = "Extend 15 min";
      p = action(c, "RESUME", "", "", id * 10 + 1);
      s = action(c, "EXTEND", "", "", id * 10 + 2);
    } else if (Engine.sleeping(d, ZonedDateTime.now())) {
      mode = "SLEEP MODE";
      long[] w = Engine.sleepWindow(d, ZonedDateTime.now());
      title = "Rest until " + MainActivity.epochTime(w[1]);
      subtitle = "Calls and your selected apps are available";
      primary = "Phone";
      secondary = "Emergency Exit";
      p =
          PendingIntent.getActivity(
              c,
              id * 10 + 1,
              new Intent(Intent.ACTION_DIAL),
              PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
      s = action(c, "EMERGENCY", "", "", id * 10 + 2);
      root = open(c, true, id * 10);
    } else if (Engine.outing(d, now)) {
      JSONObject o = Engine.object(d, "outing");
      mode = "ADJUSTED DAY";
      title = o.optString("reason", "Outing");
      subtitle = "Until " + MainActivity.epochTime(o.optLong("end"));
      primary = "I’m back";
      secondary = "View plan";
      p = action(c, "BACK", "", "", id * 10 + 1);
    } else {
      JSONObject t = Engine.current(d, LocalDateTime.now()), f = Engine.object(d, "focus");
      if (t != null) {
        title = t.optString("title");
        String task = t.optString("id"),
            date = task.equals(f.optString("taskId")) ? f.optString("date") : Engine.date();
        boolean linked = task.equals(f.optString("taskId"));
        mode =
            linked
                ? (f.optBoolean("running") ? "FOCUSING" : "PAUSED")
                : t.optInt("start") > Engine.minute(LocalTime.now()) ? "UP NEXT" : "READY";
        subtitle =
            linked
                ? "Session ends at "
                    + MainActivity.epochTime(
                        now + Math.max(0, f.optLong("targetMs") - Engine.elapsed(f, now)))
                : Engine.time(t.optInt("start")) + " · " + t.optInt("duration") + " min";
        if (linked && !f.optBoolean("running"))
          subtitle =
              Engine.duration(Math.max(0, f.optLong("targetMs") - Engine.elapsed(f, now)))
                  + " remaining";
        primary = linked && f.optBoolean("running") ? "Pause" : "Start";
        secondary = linked && f.optBoolean("small") ? "Small step done" : "Done";
        p = action(c, "TOGGLE", date, task, id * 10 + 1);
        s = action(c, "DONE", date, task, id * 10 + 2);
      } else {
        title = "Your day is complete";
        subtitle = "Review today and plan tomorrow";
        primary = "Review day";
      }
    }
    v.setTextViewText(R.id.widget_mode, mode);
    v.setTextViewText(R.id.widget_title, title);
    v.setTextViewText(R.id.widget_subtitle, subtitle);
    v.setTextViewText(
        R.id.widget_primary,
        compact
            ? ("Pause".equals(primary)
                ? "Ⅱ"
                : "Start".equals(primary)
                    ? "▶"
                    : "Phone".equals(primary) ? "☎" : "Open".equals(primary) ? "↗" : "↗")
            : primary);
    v.setOnClickPendingIntent(R.id.widget_root, root);
    v.setOnClickPendingIntent(R.id.widget_primary, compact && "SLEEP MODE".equals(mode) ? root : p);
    if (!compact) {
      int[] counts = Engine.essentialCounts(d, LocalDate.now());
      v.setTextViewText(R.id.widget_count, counts[0] + "/" + counts[1] + " essentials");
      v.setTextViewText(R.id.widget_secondary, secondary);
      v.setTextColor(R.id.widget_secondary, "Emergency Exit".equals(secondary) ? Ui.RED : Ui.TEXT);
      v.setOnClickPendingIntent(R.id.widget_secondary, s);
    }
    m.updateAppWidget(id, v);
  }
}
