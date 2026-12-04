package com.joel.forge;

import android.content.Context;
import java.time.LocalDate;
import java.util.function.Consumer;
import org.json.JSONObject;

/** A single atomic preferences document avoids split writes between widget, guard and UI. */
public final class Store {
  private static final Object LOCK = new Object();

  public static JSONObject read(Context c) {
    synchronized (LOCK) {
      String raw = c.getSharedPreferences("forge", 0).getString("state", null);
      JSONObject data;
      try {
        data = raw == null ? Engine.defaults() : new JSONObject(raw);
      } catch (Exception e) {
        throw new IllegalStateException(
            "Could not read saved FORGE data. Export a backup before resetting.", e);
      }
      boolean needsSave =
          raw == null
              || data.optInt("plannerVersion") < 1
              || data.optInt("scheduleVersion") < 1
              || !Engine.object(data, "days").has(Engine.date());
      Planner.migrate(data);
      Schedules.migrate(data);
      JSONObject previousDay = Engine.object(data, "days").optJSONObject(Engine.date());
      int previousRevision = previousDay == null ? -1 : previousDay.optInt("scheduleRevision");
      Engine.day(data, LocalDate.now());
      if (needsSave
          || previousRevision != Engine.day(data, LocalDate.now()).optInt("scheduleRevision"))
        write(c, data);
      return data;
    }
  }

  public static void edit(Context c, Consumer<JSONObject> change) {
    synchronized (LOCK) {
      JSONObject d = read(c);
      change.accept(d);
      write(c, d);
      if (!Engine.bypass(d, System.currentTimeMillis())) {
        android.app.NotificationManager notifications =
            c.getSystemService(android.app.NotificationManager.class);
        notifications.cancel(77);
        notifications.cancel(78);
      }
    }
    ForgeWidget.refresh(c);
    Scheduler.schedule(c);
  }

  public static void replace(Context c, JSONObject d) {
    Engine.validate(d);
    synchronized (LOCK) {
      write(c, d);
    }
    ForgeWidget.refresh(c);
    Scheduler.schedule(c);
  }

  private static void write(Context c, JSONObject d) {
    if (!c.getSharedPreferences("forge", 0).edit().putString("state", d.toString()).commit())
      throw new IllegalStateException("Unable to save changes");
  }
}
