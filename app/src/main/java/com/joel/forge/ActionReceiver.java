package com.joel.forge;

import android.content.*;
import java.time.*;
import org.json.JSONObject;

public class ActionReceiver extends BroadcastReceiver {
  @Override
  public void onReceive(Context c, Intent intent) {
    String action = intent.getAction();
    if (action == null) return;
    if (action.equals("com.joel.forge.ACTIVITY_START")
        || action.equals("com.joel.forge.ACTIVITY_SKIP")) {
      Store.edit(
          c,
          d ->
              ActivityActions.apply(
                  d,
                  intent.getStringExtra("date"),
                  intent.getStringExtra("blockId"),
                  intent.getIntExtra("expectedStart", -1),
                  action.endsWith("START") ? "START" : "SKIP",
                  System.currentTimeMillis()));
      c.getSystemService(android.app.NotificationManager.class)
          .cancel(intent.getIntExtra("notificationId", 0));
      return;
    }
    if (action.endsWith("TODO_DONE") || action.endsWith("TODO_SNOOZE")) {
      String todoId = intent.getStringExtra("todoId");
      long now = System.currentTimeMillis();
      Store.edit(
          c,
          d -> {
            JSONObject t = todoId == null ? null : Planner.find(d, todoId);
            if (t != null && !t.optBoolean("done")) {
              if (action.endsWith("TODO_DONE")) Planner.complete(d, todoId, true, now);
              else Engine.put(t, "remindAt", now + 15 * 60000L);
            } else if (action.endsWith("TODO_SNOOZE") && (todoId == null || todoId.isEmpty())) {
              Engine.array(d, "blockSnoozes")
                  .put(
                      Engine.obj(
                          "id",
                          Engine.id(),
                          "date",
                          intent.getStringExtra("date"),
                          "blockId",
                          intent.getStringExtra("blockId"),
                          "at",
                          now + 15 * 60000L));
            }
          });
      c.getSystemService(android.app.NotificationManager.class)
          .cancel(intent.getIntExtra("notificationId", 0));
      return;
    }
    if (action.endsWith("EMERGENCY")) {
      Store.edit(c, d -> Engine.emergency(d, System.currentTimeMillis()));
      Scheduler.emergencyNotice(c);
      return;
    }
    if (action.endsWith("EXTEND")) {
      Store.edit(
          c,
          d -> {
            Engine.put(
                d,
                "overrideUntil",
                Math.max(System.currentTimeMillis(), d.optLong("overrideUntil")) + 15 * 60000L);
            Engine.history(d, "Extended emergency access (no penalty)", System.currentTimeMillis());
          });
      Scheduler.emergencyNotice(c);
      return;
    }
    if (action.endsWith("RESUME")) {
      Store.edit(c, d -> Engine.put(d, "overrideUntil", 0));
      return;
    }
    if (action.endsWith("BACK")) {
      Store.edit(
          c,
          d -> {
            Engine.put(Engine.object(d, "outing"), "end", System.currentTimeMillis());
            Engine.history(d, "Returned from outing", System.currentTimeMillis());
          });
      return;
    }
    String date = intent.getStringExtra("date"), id = intent.getStringExtra("taskId");
    if (date == null || id == null) return;
    // A widget captures a task ID. A stale click must never complete a different task.
    Store.edit(
        c,
        d -> {
          JSONObject t = Engine.findTask(d, date, id);
          if (!Engine.actionable(t)) return;
          if (action.endsWith("DONE")) Engine.complete(d, date, id, System.currentTimeMillis());
          else if (action.endsWith("TOGGLE")) {
            JSONObject f = Engine.object(d, "focus");
            if (id.equals(f.optString("taskId")) && f.optBoolean("running"))
              Engine.pauseFocus(d, System.currentTimeMillis());
            else Engine.startFocus(d, date, id, false, System.currentTimeMillis());
          }
        });
  }
}
