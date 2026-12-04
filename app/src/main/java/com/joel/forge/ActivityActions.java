package com.joel.forge;

import java.time.*;
import org.json.*;

/** Stable notification targets never act on a replacement, moved or completed activity. */
final class ActivityActions {
  static JSONObject target(JSONObject d, String date, String id, int expectedStart) {
    JSONObject t = Engine.findTask(d, date == null ? "" : date, id == null ? "" : id);
    if (!Engine.actionable(t) || t.optInt("start") != expectedStart) return null;
    return t;
  }

  static boolean apply(
      JSONObject d, String date, String id, int expectedStart, String action, long now) {
    JSONObject t = target(d, date, id, expectedStart);
    if (t == null) return false;
    long end =
        LocalDate.parse(date)
            .atStartOfDay(ZoneId.systemDefault())
            .plusMinutes(t.optInt("start") + t.optInt("duration"))
            .toInstant()
            .toEpochMilli();
    if (now >= end) return false;
    if (action.equals("START")) {
      if (t.optLong("actualStartedAt") > 0) return false;
      if (Schedules.slot(t).isEmpty()) Engine.startFocus(d, date, id, false, now);
      else {
        Engine.settleFocus(d, now);
        Engine.put(t, "status", "running");
        Engine.history(d, "Started meal: " + t.optString("title"), now);
      }
      Engine.put(t, "actualStartedAt", now);
    } else if (action.equals("SKIP")) {
      if (id.equals(Engine.object(d, "focus").optString("taskId"))
          && date.equals(Engine.object(d, "focus").optString("date"))) Engine.settleFocus(d, now);
      Engine.put(t, "status", "excused");
      Engine.put(t, "reason", "Skipped from reminder");
      Engine.put(t, "skippedAt", now);
      Engine.history(d, "Skipped from reminder: " + t.optString("title"), now);
    } else return false;
    Engine.put(Engine.day(d, LocalDate.parse(date)), "dayEdited", true);
    return true;
  }

  static void reschedule(
      JSONObject d, String date, String id, int expectedStart, int start, long now) {
    JSONObject t = target(d, date, id, expectedStart);
    if (t == null || Schedules.protectedTask(d, t))
      throw new IllegalArgumentException(
          "This activity changed or has already started. Open Plan to review it.");
    JSONObject copy = Engine.copy(t);
    Engine.put(copy, "start", start);
    Engine.validateTask(copy);
    long at =
        LocalDate.parse(date)
            .atStartOfDay(ZoneId.systemDefault())
            .plusMinutes(start)
            .toInstant()
            .toEpochMilli();
    if (at <= now) throw new IllegalArgumentException("Choose an upcoming time.");
    Engine.put(t, "start", start);
    t.remove("defaultMeal");
    Engine.put(Engine.day(d, LocalDate.parse(date)), "dayEdited", true);
    Engine.history(
        d, "Changed time from reminder: " + t.optString("title") + " → " + Engine.time(start), now);
  }
}
