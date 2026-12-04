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
            CHANNEL, "To-dos & daily check", NotificationManager.IMPORTANCE_DEFAULT);
    ch.setDescription("Reminders you choose and linked activity checklists");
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
      String message;
      Intent open =
          new Intent(c, MainActivity.class)
              .setData(Uri.parse("forge://reminder/" + id))
              .putExtra("route", e.type.equals("closing") ? "closing" : "todos")
              .putExtra("date", e.date)
              .putExtra("blockId", e.blockId)
              .putExtra("todoId", e.todoId);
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
      else if (e.type.equals("activity")) message = "Your planned activity is starting.";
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
              .setContentIntent(
                  PendingIntent.getActivity(
                      c,
                      id,
                      open,
                      PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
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
