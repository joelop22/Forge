package com.joel.forge;

import android.content.*;

public class ScheduleReceiver extends BroadcastReceiver {
  @Override
  public void onReceive(Context c, Intent i) {
    if ("com.joel.forge.BOUNDARY".equals(i.getAction())
        && System.currentTimeMillis() - i.getLongExtra("at", 0) < 300000) {
      String type = i.getStringExtra("type"), title = i.getStringExtra("title");
      if ("overrideEnd".equals(type)) {
        c.getSystemService(android.app.NotificationManager.class).cancel(77);
        c.getSystemService(android.app.NotificationManager.class).cancel(78);
      }
      if ("outingStart".equals(type))
        Store.edit(
            c,
            d -> {
              if (Engine.object(d, "focus").optBoolean("running"))
                Engine.pauseFocus(d, System.currentTimeMillis());
            });
      if ("overrideWarning".equals(type))
        Scheduler.notify(
            c, 78, title, "Extend access if you still need it. Calls remain available.", false);
      else if (!"refresh".equals(type) && !"planner".equals(type))
        Scheduler.notify(
            c,
            40,
            title == null ? "Your routine" : title,
            "sleep".equals(type)
                ? "Your allowed apps and calling remain available."
                : "Tap to review your day.",
            "sleep".equals(type));
    }
    PlannerNotifications.dispatch(c, System.currentTimeMillis());
    ForgeWidget.refresh(c);
    Scheduler.schedule(c);
  }
}
