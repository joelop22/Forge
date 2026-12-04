package com.joel.forge;

import java.time.*;
import java.util.*;
import org.json.*;

/** User-owned to-dos are separate from timed activities. No automatic carry-over or AI writes. */
final class Planner {
  static JSONObject todo(String title, String date) {
    return Engine.obj(
        "id",
        Engine.id(),
        "title",
        title,
        "date",
        date,
        "blockId",
        "",
        "category",
        "Personal",
        "minutes",
        0,
        "done",
        false,
        "remindAt",
        0,
        "deadline",
        0,
        "createdAt",
        System.currentTimeMillis());
  }

  static JSONObject find(JSONObject d, String id) {
    JSONArray a = Engine.array(d, "todos");
    for (int i = 0; i < a.length(); i++) {
      JSONObject t = a.optJSONObject(i);
      if (t != null && id.equals(t.optString("id"))) return t;
    }
    return null;
  }

  static List<JSONObject> todos(JSONObject d, String date, String block, boolean includeDone) {
    List<JSONObject> out = new ArrayList<>();
    JSONArray a = Engine.array(d, "todos");
    for (int i = 0; i < a.length(); i++) {
      JSONObject t = a.optJSONObject(i);
      if (t == null) continue;
      if (date != null && !date.equals(t.optString("date"))) continue;
      if (block != null && !block.equals(t.optString("blockId"))) continue;
      if (includeDone || !t.optBoolean("done")) out.add(t);
    }
    out.sort(
        Comparator.<JSONObject>comparingInt(t -> t.optBoolean("done") ? 1 : 0)
            .thenComparingInt(
                t ->
                    t.optString("date").equals(t.optString("topDate"))
                            && !t.optString("topDate").isEmpty()
                        ? 0
                        : 1)
            .thenComparingLong(
                t -> t.optLong("deadline") == 0 ? Long.MAX_VALUE : t.optLong("deadline"))
            .thenComparingLong(t -> t.optLong("createdAt")));
    return out;
  }

  static void save(JSONObject d, JSONObject t) {
    validateTodo(t);
    JSONArray a = Engine.array(d, "todos");
    for (int i = 0; i < a.length(); i++)
      if (a.optJSONObject(i).optString("id").equals(t.optString("id"))) {
        try {
          a.put(i, t);
        } catch (JSONException e) {
          throw new IllegalStateException(e);
        }
        return;
      }
    a.put(t);
  }

  static void validateTodo(JSONObject t) {
    if (t == null
        || t.optString("id").isEmpty()
        || t.optString("title").trim().isEmpty()
        || t.optString("title").length() > 160)
      throw new IllegalArgumentException("Enter a to-do name (up to 160 characters).");
    if (!t.optString("date").isEmpty()) LocalDate.parse(t.optString("date"));
    if (t.optInt("minutes") < 0 || t.optInt("minutes") > 1440)
      throw new IllegalArgumentException("Use an estimate from 0 to 1440 minutes.");
    if (t.optLong("remindAt") < 0 || t.optLong("deadline") < 0)
      throw new IllegalArgumentException("Invalid reminder time.");
    if (t.optString("date").isEmpty() && !t.optString("blockId").isEmpty())
      throw new IllegalArgumentException("Choose a date before linking an activity.");
  }

  static void complete(JSONObject d, String id, boolean done, long now) {
    JSONObject t = find(d, id);
    if (t == null) return;
    Engine.put(t, "done", done);
    Engine.put(t, "completedAt", done ? now : 0);
    Engine.put(t, "remindAt", 0);
    Engine.history(
        d, (done ? "Completed to-do: " : "Reopened to-do: ") + t.optString("title"), now);
  }

  static void move(JSONObject d, String id, String date, long now) {
    if (!date.isEmpty()) LocalDate.parse(date);
    JSONObject t = find(d, id);
    if (t == null || t.optBoolean("done")) return;
    String previous = t.optString("date");
    Engine.history(
        d,
        "Moved to-do: "
            + t.optString("title")
            + " · "
            + (previous.isEmpty() ? "Inbox" : previous)
            + " → "
            + (date.isEmpty() ? "Inbox" : date),
        now);
    Engine.put(t, "previousDate", previous);
    Engine.put(t, "date", date);
    Engine.put(t, "blockId", "");
    Engine.put(t, "remindAt", 0);
    Engine.put(t, "topDate", "");
  }

  static void migrate(JSONObject d) {
    if (d.optInt("plannerVersion") >= 1) return;
    // Stop sample routines for new dates; existing days, recurring work and templates are
    // untouched.
    Engine.put(d, "autoRoutine", false);
    Engine.put(d, "reminderBaselineAt", System.currentTimeMillis());
    JSONArray old = Engine.array(d, "inbox");
    for (int i = 0; i < old.length(); i++) {
      JSONObject n = old.optJSONObject(i);
      if (n == null || n.optString("text").isEmpty()) continue;
      String id = "idea-" + n.optString("id", String.valueOf(i));
      if (find(d, id) != null) continue;
      JSONObject t = todo(n.optString("text"), "");
      Engine.put(t, "id", id);
      Engine.put(t, "done", n.optBoolean("done"));
      Engine.put(t, "createdAt", n.optLong("at"));
      save(d, t);
    }
    Engine.put(d, "plannerVersion", 1);
  }

  static String blockLabel(JSONObject d, JSONObject t) {
    if (t.optString("blockId").isEmpty() || t.optString("date").isEmpty()) return "Anytime";
    JSONObject b = Engine.findTask(d, t.optString("date"), t.optString("blockId"));
    return b == null ? "Anytime · activity removed" : b.optString("title");
  }

  static int load(JSONObject d, LocalDate date, String block, String except) {
    int total = 0;
    for (JSONObject t : todos(d, date.toString(), block, false))
      if (!t.optString("id").equals(except)) total += t.optInt("minutes");
    return total;
  }

  static String capacityWarning(JSONObject d, JSONObject t) {
    if (t.optString("date").isEmpty() || t.optString("blockId").isEmpty()) return "";
    JSONObject b = Engine.findTask(d, t.optString("date"), t.optString("blockId"));
    if (b == null) return "The linked activity was removed. Choose another activity.";
    int total =
        load(d, LocalDate.parse(t.optString("date")), t.optString("blockId"), t.optString("id"))
            + t.optInt("minutes");
    return total > b.optInt("duration")
        ? "To-do estimates total "
            + total
            + " min, but "
            + b.optString("title")
            + " has "
            + b.optInt("duration")
            + " min. Save anyway?"
        : "";
  }

  static String activityWarning(JSONObject d, LocalDate date, JSONObject candidate) {
    int s = candidate.optInt("start"),
        e = s + candidate.optInt("duration"),
        buffer = d.optInt("bufferMinutes", 0);
    for (JSONObject t : Engine.tasks(d, date)) {
      if (t.optString("id").equals(candidate.optString("id")) || !Engine.actionable(t)) continue;
      int a = t.optInt("start"), b = a + t.optInt("duration");
      if (s < b && e > a) return "Overlaps with " + t.optString("title") + ". Save anyway?";
      if (buffer > 0 && ((s >= b && s - b < buffer) || (a >= e && a - e < buffer)))
        return "This leaves less than your "
            + buffer
            + " min buffer near "
            + t.optString("title")
            + ". Save anyway?";
    }
    return "";
  }

  static int available(JSONObject d, LocalDateTime now) {
    int m = Engine.minute(now.toLocalTime()), end = 1440;
    for (JSONObject b : Engine.tasks(d, now.toLocalDate()))
      if (Engine.actionable(b)) {
        int s = b.optInt("start"), e = s + b.optInt("duration");
        if (s <= m && e > m) end = Math.min(end, e);
        else if (s > m) end = Math.min(end, Math.max(m, s - d.optInt("bufferMinutes", 0)));
      }
    if (d.optBoolean("sleepEnabled")) {
      LocalDate night = now.toLocalDate();
      JSONObject over = Engine.object(d, "sleepOverrides").optJSONObject(night.toString());
      if ((over != null && !over.optBoolean("skip"))
          || (over == null && Engine.sleepDay(d, night))) {
        int start =
            over == null ? d.optInt("sleepStart") : over.optInt("start", d.optInt("sleepStart"));
        if (start > m) end = Math.min(end, start);
      }
    }
    long[] sleep = Engine.sleepWindow(d, now.atZone(ZoneId.systemDefault()));
    if (sleep != null) return 0;
    if (Engine.outing(d, now.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())) return 0;
    return Math.max(0, end - m);
  }

  static JSONObject next(JSONObject d, LocalDateTime now, int requested) {
    int available = Math.min(requested, available(d, now));
    if (available <= 0) return null;
    String active = "";
    int m = Engine.minute(now.toLocalTime());
    for (JSONObject b : Engine.tasks(d, now.toLocalDate()))
      if (Engine.actionable(b)
          && b.optInt("start") <= m
          && b.optInt("start") + b.optInt("duration") > m) {
        active = b.optString("id");
        break;
      }
    JSONObject unknown = null;
    for (JSONObject t : todos(d, now.toLocalDate().toString(), null, false)) {
      String block = t.optString("blockId");
      if (!block.isEmpty() && !block.equals(active)) continue;
      if (t.optInt("minutes") == 0) {
        if (unknown == null) unknown = t;
        continue;
      }
      if (t.optInt("minutes") <= available) return t;
    }
    return unknown;
  }

  static void postponeReminders(JSONObject d, long start, long end) {
    for (JSONObject t : todos(d, null, null, false))
      if (t.optLong("remindAt") >= start && t.optLong("remindAt") < end) {
        Engine.put(t, "reminderBeforeOuting", t.optLong("remindAt"));
        Engine.put(t, "remindAt", end);
      }
  }

  static int staleCount(JSONObject d, LocalDate today) {
    int n = 0;
    for (JSONObject t : todos(d, null, null, false))
      if (!t.optString("date").isEmpty() && LocalDate.parse(t.optString("date")).isBefore(today))
        n++;
    return n;
  }

  static void restart(JSONObject d, LocalDate today, long now) {
    JSONObject f = Engine.object(d, "focus");
    if (!f.optString("date").isEmpty() && LocalDate.parse(f.optString("date")).isBefore(today))
      Engine.settleFocus(d, now);
    for (JSONObject t : new ArrayList<>(todos(d, null, null, false)))
      if (!t.optString("date").isEmpty() && LocalDate.parse(t.optString("date")).isBefore(today))
        move(d, t.optString("id"), "", now);
    for (String key : Engine.keys(Engine.object(d, "days")))
      if (LocalDate.parse(key).isBefore(today))
        for (JSONObject b : Engine.tasks(d, LocalDate.parse(key)))
          if (Engine.actionable(b)) {
            Engine.put(b, "status", "excused");
            Engine.put(b, "reason", "Fresh start; retained in history");
          }
    Engine.put(d, "restartAt", today.toString());
    Engine.history(d, "Started fresh; unfinished older to-dos parked in Inbox", now);
  }

  static int topCount(JSONObject d, String date) {
    int n = 0;
    for (JSONObject t : todos(d, date, null, false)) if (date.equals(t.optString("topDate"))) n++;
    return n;
  }

  static void priority(JSONObject d, String id, boolean enabled) {
    JSONObject t = find(d, id);
    if (t == null) return;
    String date = t.optString("date");
    if (enabled
        && (date.isEmpty() || (!date.equals(t.optString("topDate")) && topCount(d, date) >= 3)))
      throw new IllegalArgumentException("Choose up to three priorities for this day.");
    Engine.put(t, "topDate", enabled ? date : "");
  }
}
