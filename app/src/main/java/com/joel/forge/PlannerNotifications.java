package com.joel.forge;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import java.util.*;
import org.json.*;

final class PlannerNotifications {
  static final String CHANNEL = "forge_todos";

  static void channel(Context c) {
    NotificationChannel ch =
        new NotificationChannel(
            CHANNEL, "Activities, meals & to-dos", NotificationManager.IMPORTANCE_DEFAULT);
    ch.setDescription("Activity actions, meals, chosen reminders and daily checks");
    ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
    c.getSystemService(NotificationManager.class).createNotificationChannel(ch);
  }

  static void dispatch(Context c, long now) {
    JSONObject d = Store.read(c);
    List<ReminderPlan.Event> due = ReminderPlan.due(d, now);
    if (due.isEmpty()) return;
    // Record before scheduling again; every event at this boundary is handled, not just the first.
    Store.edit(c, x -> ReminderPlan.mark(x, due, now));
    channel(c);
    if (Build.VERSION.SDK_INT >= 33
        && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED) return;
    for (ReminderPlan.Event e : due) {
      int id = notificationId(e.key);
      boolean activity = e.type.equals("activity") || e.type.equals("block");
      JSONObject task = activity ? Engine.findTask(d, e.date, e.blockId) : null;
      String message;
      Intent open =
          new Intent(c, MainActivity.class)
              .setData(Uri.parse("forge://reminder/" + id))
              .putExtra(
                  "route", e.type.equals("closing") ? "closing" : activity ? "activity" : "todos")
              .putExtra("date", e.date)
              .putExtra("blockId", e.blockId)
              .putExtra("todoId", e.todoId)
              .putExtra("expectedStart", task == null ? -1 : task.optInt("start"));
      if (e.type.equals("todo")) {
        JSONObject t = Planner.find(d, e.todoId);
        message =
            Planner.blockLabel(d, t)
                + (t.optLong("deadline") > 0
                    ? " · Due " + PlannerUi.labelTime("", t.optLong("deadline"))
                    : "");
      } else if (e.type.equals("closing"))
        message = "Review today, move unfinished to-dos and pick tomorrow’s top three.";
      else if (e.type.equals("end"))
        message = "Review unfinished to-dos: keep today, move to tomorrow, or pick another day.";
      else if (e.type.equals("activity"))
        message =
            "Planned for "
                + Engine.time(task.optInt("start"))
                + ". Start, skip or choose another time.";
      else {
        StringBuilder s = new StringBuilder();
        for (JSONObject t : Planner.todos(d, e.date, e.blockId, false)) {
          if (s.length() > 0) s.append("\n");
          s.append("• ").append(t.optString("title"));
        }
        message = s.toString();
      }
      Notification.Builder n =
          new Notification.Builder(c, CHANNEL)
              .setSmallIcon(R.drawable.ic_notification)
              .setContentTitle(e.title)
              .setContentText(message)
              .setStyle(new Notification.BigTextStyle().bigText(message))
              .setAutoCancel(true)
              .setOnlyAlertOnce(true)
              .setCategory(Notification.CATEGORY_REMINDER)
              .setVisibility(
                  d.optBoolean("lockscreenReminders", true)
                      ? Notification.VISIBILITY_PUBLIC
                      : Notification.VISIBILITY_PRIVATE)
              .setContentIntent(
                  PendingIntent.getActivity(
                      c,
                      id,
                      open,
                      PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
      if (activity && task != null) {
        String slot = Schedules.slot(task);
        n.addAction(
            quickAction(
                slot.isEmpty() ? "Start now" : "Start " + slot.toLowerCase(Locale.ROOT),
                activityAction(c, e, "ACTIVITY_START", id, task.optInt("start")),
                false));
        n.addAction(
            quickAction(
                "Skip", activityAction(c, e, "ACTIVITY_SKIP", id, task.optInt("start")), false));
        Intent change =
            new Intent(open)
                .setData(Uri.parse("forge://change-time/" + id))
                .putExtra("route", "activityTime")
                .putExtra("notificationId", id);
        n.addAction(
            quickAction(
                "Change time",
                PendingIntent.getActivity(
                    c,
                    id,
                    change,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE),
                true));
        c.getSystemService(NotificationManager.class).notify(id, n.build());
        continue;
      }
      if (e.type.equals("todo"))
        n.addAction(
            new Notification.Action.Builder(null, "Done", action(c, e, "TODO_DONE", id)).build());
      if (e.type.equals("todo") || e.type.equals("block") || e.type.equals("end"))
        n.addAction(
            new Notification.Action.Builder(null, "Remind later", action(c, e, "TODO_SNOOZE", id))
                .build());
      n.addAction(
          new Notification.Action.Builder(
                  null,
                  "Open",
                  PendingIntent.getActivity(
                      c,
                      id,
                      open,
                      PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE))
              .build());
      c.getSystemService(NotificationManager.class).notify(id, n.build());
    }
  }

  static int notificationId(String key) {
    return 10000 + Math.floorMod(key.hashCode(), 1000000000);
  }

  static Notification.Action quickAction(String title, PendingIntent intent, boolean unlock) {
    Notification.Action.Builder builder = new Notification.Action.Builder(null, title, intent);
    if (Build.VERSION.SDK_INT >= 31) builder.setAuthenticationRequired(unlock);
    return builder.build();
  }

  static PendingIntent activityAction(
      Context c, ReminderPlan.Event e, String verb, int id, int start) {
    return PendingIntent.getBroadcast(
        c,
        id,
        new Intent(c, ActionReceiver.class)
            .setAction("com.joel.forge." + verb)
            .setData(Uri.parse("forge://activity-action/" + id + "/" + verb))
            .putExtra("date", e.date)
            .putExtra("blockId", e.blockId)
            .putExtra("expectedStart", start)
            .putExtra("notificationId", id),
        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
  }

  static PendingIntent action(Context c, ReminderPlan.Event e, String action, int notification) {
    return PendingIntent.getBroadcast(
        c,
        notification,
        new Intent(c, ActionReceiver.class)
            .setAction("com.joel.forge." + action)
            .setData(Uri.parse("forge://todo-action/" + notification + "/" + action))
            .putExtra("todoId", e.todoId)
            .putExtra("date", e.date)
            .putExtra("blockId", e.blockId)
            .putExtra("notificationId", notification),
        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
  }
}
