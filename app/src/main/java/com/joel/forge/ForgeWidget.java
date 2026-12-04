package com.joel.forge;

import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.RemoteViews;
import java.time.*;
import java.util.List;
import org.json.JSONObject;

public class ForgeWidget extends AppWidgetProvider {
  @Override
  public void onUpdate(Context c, AppWidgetManager manager, int[] ids) {
    for (int id : ids) update(c, manager, id, this instanceof CompactWidget);
    Scheduler.schedule(c);
  }

  @Override
  public void onAppWidgetOptionsChanged(
      Context c, AppWidgetManager manager, int id, Bundle options) {
    update(c, manager, id, this instanceof CompactWidget);
  }

  static void refresh(Context c) {
    AppWidgetManager manager = AppWidgetManager.getInstance(c);
    for (Class<?> type : new Class<?>[] {ForgeWidget.class, CompactWidget.class})
      for (int id : manager.getAppWidgetIds(new ComponentName(c, type)))
        update(c, manager, id, type == CompactWidget.class);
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

  static void update(Context c, AppWidgetManager manager, int id, boolean compact) {
    manager.updateAppWidget(id, views(c, id, compact, Store.read(c)));
  }

  static Bitmap glyph(Context c, String name, int color) {
    int size = Ui.dp(c, 24);
    Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
    Ui.Icon icon = new Ui.Icon(c, name, color);
    icon.layout(0, 0, size, size);
    icon.draw(new Canvas(bitmap));
    return bitmap;
  }

  /** Uses the same persisted activity IDs as the app; theme changes do not reset state. */
  static RemoteViews views(Context c, int id, boolean compact, JSONObject d) {
    ThemePalette palette = Appearance.palette(c);
    long now = System.currentTimeMillis();
    RemoteViews v =
        new RemoteViews(
            c.getPackageName(), compact ? R.layout.widget_compact : R.layout.widget_main);
    v.setInt(
        R.id.widget_root,
        "setBackgroundResource",
        palette.dark ? R.drawable.widget_glass_dark : R.drawable.widget_glass_light);
    v.setTextColor(R.id.widget_mode, palette.accent);
    v.setTextColor(R.id.widget_title, palette.text);
    v.setTextColor(R.id.widget_subtitle, palette.muted);
    v.setTextColor(R.id.widget_timer, palette.muted);
    String mode = "FORGE",
        title = "Your day, with direction",
        subtitle = "Tap to review today",
        first = "Open",
        second = "Plan",
        firstIcon = "arrow",
        secondIcon = "schedule",
        next = "";
    PendingIntent open = open(c, false, id * 10), primary = open, secondary = open;
    boolean sleep = false;
    long remaining = -1;
    boolean running = false;
    int progress = -1;
    if (!d.optBoolean("onboarded")) {
      title = "Set up your routine";
      subtitle = "No account needed";
    } else if (Engine.bypass(d, now)) {
      mode = "EMERGENCY ACCESS";
      title = "Restrictions paused";
      subtitle = "Until " + MainActivity.epochTime(d.optLong("overrideUntil"));
      first = "Resume";
      second = "Extend";
      firstIcon = "play";
      secondIcon = "clock";
      primary = action(c, "RESUME", "", "", id * 10 + 1);
      secondary = action(c, "EXTEND", "", "", id * 10 + 2);
    } else if (Engine.sleeping(d, ZonedDateTime.now())) {
      sleep = true;
      mode = "SLEEP MODE";
      long[] window = Engine.sleepWindow(d, ZonedDateTime.now());
      title = "Until " + MainActivity.epochTime(window[1]);
      subtitle = "Your essential apps stay available";
      open = open(c, true, id * 10);
      first = "Open apps";
      firstIcon = "grid";
      primary = open;
    } else if (Engine.outing(d, now)) {
      JSONObject o = Engine.object(d, "outing");
      mode = "ADJUSTED DAY";
      title = o.optString("reason", "Outing");
      subtitle = "Until " + MainActivity.epochTime(o.optLong("end"));
      first = "I’m back";
      second = "Extend";
      firstIcon = "check";
      secondIcon = "clock";
      primary = action(c, "BACK", "", "", id * 10 + 1);
      secondary =
          PendingIntent.getActivity(
              c,
              id * 10 + 2,
              new Intent(c, MainActivity.class).putExtra("route", "outing"),
              PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    } else {
      JSONObject task = Engine.current(d, LocalDateTime.now()), f = Engine.object(d, "focus");
      if (task != null) {
        String taskId = task.optString("id");
        boolean linked = taskId.equals(f.optString("taskId"));
        String date = linked ? f.optString("date") : Engine.date();
        title = task.optString("title");
        running = linked && f.optBoolean("running");
        mode =
            linked
                ? (running ? "FOCUSING" : "PAUSED")
                : task.optInt("start") > Engine.minute(LocalTime.now()) ? "UP NEXT" : "NOW";
        subtitle =
            Engine.time(task.optInt("start")) + " · " + task.optInt("duration") + " min planned";
        if (linked) {
          long elapsed = Engine.elapsed(f, now), target = f.optLong("targetMs");
          remaining = Math.max(0, target - elapsed);
          progress = (int) Math.min(100, Math.max(0, elapsed * 100 / Math.max(1, target)));
          subtitle =
              remaining == 0
                  ? "Session time reached"
                  : Engine.duration(remaining + 59999) + " left";
        }
        first = running ? "Pause" : linked ? "Resume" : "Start";
        firstIcon = running ? "pause" : "play";
        second = linked && f.optBoolean("small") ? "Step done" : "Done";
        secondIcon = "check";
        primary = action(c, "TOGGLE", date, taskId, id * 10 + 1);
        secondary = action(c, "DONE", date, taskId, id * 10 + 2);
        JSONObject following = Engine.next(d, LocalDateTime.now(), taskId);
        if (following != null)
          next =
              "Next · "
                  + following.optString("title")
                  + ", "
                  + Engine.time(following.optInt("start"));
      } else {
        title = "Your day is complete";
        subtitle = "Review today and plan tomorrow";
        first = "Review";
        primary =
            PendingIntent.getActivity(
                c,
                id * 10 + 1,
                new Intent(c, MainActivity.class).putExtra("route", "review"),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
      }
    }
    List<JSONObject> todoList = Planner.todos(d, Engine.date(), null, true);
    int todoDone = 0;
    for (JSONObject t : todoList) if (t.optBoolean("done")) todoDone++;
    if (d.optBoolean("onboarded") && !sleep && !Engine.bypass(d, now) && !Engine.outing(d, now)) {
      JSONObject todo = Planner.next(d, LocalDateTime.now(), 1440);
      boolean focusRunning = Engine.object(d, "focus").optBoolean("running");
      if (todo != null && !focusRunning) {
        mode =
            Planner.blockLabel(d, todo).equals("Anytime")
                ? "TO-DOS TODAY"
                : Planner.blockLabel(d, todo).toUpperCase(java.util.Locale.ROOT);
        title = todo.optString("title");
        subtitle =
            todo.optInt("minutes") > 0
                ? todo.optInt("minutes") + " min estimated"
                : "Anytime today";
        first = "Done";
        firstIcon = "check";
        second = "+ Add";
        secondIcon = "plus";
        primary =
            PendingIntent.getBroadcast(
                c,
                id * 10 + 1,
                new Intent(c, ActionReceiver.class)
                    .setAction("com.joel.forge.TODO_DONE")
                    .setData(
                        android.net.Uri.parse(
                            "forge://widget-todo/" + id + "/" + todo.optString("id")))
                    .putExtra("todoId", todo.optString("id")),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        remaining = -1;
        running = false;
        progress = -1;
      } else if (todo != null) next = "To-do · " + todo.optString("title");
      if (!focusRunning) {
        second = "+ Add";
        secondIcon = "plus";
        secondary =
            PendingIntent.getActivity(
                c,
                id * 10 + 2,
                new Intent(c, MainActivity.class)
                    .setAction("com.joel.forge.ADD_TODO")
                    .putExtra("route", "addTodo"),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        if (todo == null && Engine.current(d, LocalDateTime.now()) == null) {
          title = todoList.isEmpty() ? "Create your day" : "To-dos complete";
          subtitle = "Add a to-do or plan an activity";
          first = "+ Add";
          firstIcon = "plus";
          primary = secondary;
        }
      }
    }
    v.setTextViewText(R.id.widget_mode, mode);
    v.setTextViewText(R.id.widget_title, title);
    v.setTextViewText(R.id.widget_subtitle, subtitle);
    v.setOnClickPendingIntent(R.id.widget_root, open);
    v.setViewVisibility(R.id.widget_timer, running && remaining > 0 ? View.VISIBLE : View.GONE);
    v.setViewVisibility(R.id.widget_subtitle, running && remaining > 0 ? View.GONE : View.VISIBLE);
    if (running && remaining > 0) {
      v.setChronometerCountDown(R.id.widget_timer, true);
      v.setChronometer(
          R.id.widget_timer, SystemClock.elapsedRealtime() + remaining, "%s left", true);
    } else v.setChronometer(R.id.widget_timer, SystemClock.elapsedRealtime(), null, false);
    int circle = palette.dark ? R.drawable.widget_circle_dark : R.drawable.widget_circle_light;
    if (compact) {
      v.setImageViewBitmap(R.id.widget_primary, glyph(c, firstIcon, palette.text));
      v.setInt(R.id.widget_primary, "setBackgroundResource", circle);
      v.setContentDescription(R.id.widget_primary, first);
      v.setOnClickPendingIntent(R.id.widget_primary, primary);
    } else {
      int[] count = Engine.essentialCounts(d, LocalDate.now());
      v.setTextViewText(
          R.id.widget_count,
          todoList.isEmpty() ? count[0] + " / " + count[1] : todoDone + " / " + todoList.size());
      v.setTextColor(R.id.widget_count, palette.muted);
      v.setViewVisibility(R.id.widget_count, sleep ? View.GONE : View.VISIBLE);
      v.setViewVisibility(R.id.widget_exit, sleep ? View.VISIBLE : View.GONE);
      v.setTextColor(R.id.widget_exit, palette.warning);
      v.setOnClickPendingIntent(R.id.widget_exit, action(c, "EMERGENCY", "", "", id * 10 + 9));
      v.setViewVisibility(R.id.widget_focus_actions, sleep ? View.GONE : View.VISIBLE);
      v.setViewVisibility(R.id.widget_sleep_actions, sleep ? View.VISIBLE : View.GONE);
      v.setTextViewText(R.id.widget_primary_label, first);
      v.setTextViewText(R.id.widget_secondary_label, second);
      v.setTextColor(R.id.widget_primary_label, palette.text);
      v.setTextColor(R.id.widget_secondary_label, palette.text);
      v.setImageViewBitmap(R.id.widget_primary_icon, glyph(c, firstIcon, palette.text));
      v.setImageViewBitmap(R.id.widget_secondary_icon, glyph(c, secondIcon, palette.text));
      v.setInt(R.id.widget_primary_icon, "setBackgroundResource", circle);
      v.setInt(R.id.widget_secondary_icon, "setBackgroundResource", circle);
      v.setContentDescription(R.id.widget_primary, first);
      v.setContentDescription(R.id.widget_secondary, second);
      v.setOnClickPendingIntent(R.id.widget_primary, primary);
      v.setOnClickPendingIntent(R.id.widget_secondary, secondary);
      v.setTextViewText(R.id.widget_next, next);
      v.setTextColor(R.id.widget_next, palette.muted);
      v.setViewVisibility(R.id.widget_next, next.isEmpty() ? View.GONE : View.VISIBLE);
      v.setViewVisibility(R.id.widget_progress, progress >= 0 ? View.VISIBLE : View.GONE);
      if (progress >= 0) v.setProgressBar(R.id.widget_progress, 100, progress, false);
      v.setTextColor(R.id.widget_phone, palette.text);
      v.setTextColor(R.id.widget_apps, palette.text);
      v.setOnClickPendingIntent(
          R.id.widget_phone,
          PendingIntent.getActivity(
              c,
              id * 10 + 7,
              new Intent(Intent.ACTION_DIAL),
              PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
      v.setOnClickPendingIntent(R.id.widget_apps, open);
    }
    return v;
  }
}
