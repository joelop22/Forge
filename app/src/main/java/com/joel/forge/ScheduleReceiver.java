package com.joel.forge;

import android.content.*;
import org.json.JSONObject;

public class ScheduleReceiver extends BroadcastReceiver {
  @Override
  public void onReceive(Context c, Intent i) {
    long now = System.currentTimeMillis();
    boolean boundary = "com.joel.forge.BOUNDARY_V2".equals(i.getAction());
    JSONObject event = boundary ? Scheduler.consume(c, i, now) : null;
    if (event != null) {
      String type = event.optString("type");
      if (type.equals("overrideEnd")) {
        c.getSystemService(android.app.NotificationManager.class).cancel(77);
        c.getSystemService(android.app.NotificationManager.class).cancel(78);
      }
      if (type.equals("outingStart"))
        Store.edit(
            c,
            d -> {
              if (Engine.object(d, "focus").optBoolean("running")) Engine.pauseFocus(d, now);
            });
      if (!type.equals("refresh")
          && !type.equals("planner")
          && Store.read(c).optBoolean("reminders", true))
        Scheduler.notify(
            c,
            type.equals("test") ? 703 : type.equals("overrideWarning") ? 78 : 40,
            event.optString("title"),
            type.equals("test")
                ? "Scheduled for "
                    + MainActivity.epochTime(event.optLong("at"))
                    + " · delivered "
                    + MainActivity.epochTime(now)
                : type.equals("sleep")
                    ? "Your allowed apps and calling remain available."
                    : "Tap to review your day.",
            type.equals("sleep"));
    }
    PlannerNotifications.dispatch(c, now);
    ForgeWidget.refresh(c);
    Scheduler.schedule(c, !boundary);
  }
}
