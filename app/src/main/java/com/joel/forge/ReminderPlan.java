package com.joel.forge;

import java.time.*;
import java.util.*;
import org.json.*;

/** Recomputable reminder events. A ledger handles simultaneous alarms and prevents repeats. */
final class ReminderPlan {
  static final class Event {
    final String key, type, title, date, blockId, todoId;
    final long at;

    Event(String key, String type, String title, String date, String block, String todo, long at) {
      this.key = key;
      this.type = type;
      this.title = title;
      this.date = date;
      blockId = block;
      todoId = todo;
      this.at = at;
    }
  }

  static long effective(JSONObject d, long at) {
    JSONObject outing = Engine.object(d, "outing");
    return outing.optBoolean("postponeReminders", true)
            && at >= outing.optLong("start")
            && at < outing.optLong("end")
        ? outing.optLong("end")
        : at;
  }

  static List<Event> events(JSONObject d, long now) {
    List<Event> out = new ArrayList<>();
    if (!d.optBoolean("onboarded") || !d.optBoolean("reminders", true)) return out;
    JSONObject ledger = Engine.object(d, "reminderLedger");
    for (JSONObject t : Planner.todos(d, null, null, false)) {
      long at = t.optLong("remindAt");
      if (at > 0)
        add(
            out,
            ledger,
            new Event(
                "todo:" + t.optString("id") + ":" + at,
                "todo",
                t.optString("title"),
                t.optString("date"),
                t.optString("blockId"),
                t.optString("id"),
                effective(d, at)),
            now);
    }
    LocalDate today = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate();
    for (int offset = -1; offset <= 7; offset++) {
      LocalDate date = today.plusDays(offset);
      String key = date.toString();
      for (JSONObject b : Engine.tasks(d, date))
        if (Engine.actionable(b) || "done".equals(b.optString("status"))) {
          long start =
              date.atStartOfDay(ZoneId.systemDefault())
                  .plusMinutes(b.optInt("start"))
                  .toInstant()
                  .toEpochMilli();
          List<JSONObject> todos = Planner.todos(d, key, b.optString("id"), false);
          String stable = b.optString("recurringId", b.optString("id"));
          long reminderAt =
              effective(
                  d,
                  start
                      - Math.max(0, Math.min(60, d.optInt("advanceReminderMinutes", 0))) * 60000L);
          boolean notifyStart =
              b.optBoolean("reminder", true)
                  && b.optLong("actualStartedAt") == 0
                  && Engine.actionable(b);
          if (!todos.isEmpty()) {
            if (notifyStart)
              add(
                  out,
                  ledger,
                  new Event(
                      "start:" + key + ":" + stable + ":" + b.optInt("start"),
                      "block",
                      b.optString("title") + " · " + todos.size() + " to-dos",
                      key,
                      b.optString("id"),
                      "",
                      reminderAt),
                  now);
            long end = start + b.optInt("duration") * 60000L;
            add(
                out,
                ledger,
                new Event(
                    "end:"
                        + key
                        + ":"
                        + stable
                        + ":"
                        + b.optInt("start")
                        + ":"
                        + b.optInt("duration"),
                    "end",
                    b.optString("title") + " has ended",
                    key,
                    b.optString("id"),
                    "",
                    effective(d, end)),
                now);
          } else if (notifyStart)
            add(
                out,
                ledger,
                new Event(
                    "start:" + key + ":" + stable + ":" + b.optInt("start"),
                    "activity",
                    b.optString("title"),
                    key,
                    b.optString("id"),
                    "",
                    reminderAt),
                now);
        }
      if (offset >= 0
          && d.optBoolean("closingEnabled")
          && Engine.day(d, date).optLong("closingAt") == 0) {
        long at =
            date.atStartOfDay(ZoneId.systemDefault())
                .plusMinutes(d.optInt("closingMinute", 1260))
                .toInstant()
                .toEpochMilli();
        add(
            out,
            ledger,
            new Event(
                "closing:" + key + ":" + d.optInt("closingMinute", 1260),
                "closing",
                "Close the day",
                key,
                "",
                "",
                effective(d, at)),
            now);
      }
    }
    JSONArray snoozes = Engine.array(d, "blockSnoozes");
    for (int i = 0; i < snoozes.length(); i++) {
      JSONObject s = snoozes.optJSONObject(i);
      if (s == null) continue;
      String date = s.optString("date"), block = s.optString("blockId");
      if (!Planner.todos(d, date, block, false).isEmpty())
        add(
            out,
            ledger,
            new Event(
                "snooze:" + s.optString("id"),
                "block",
                "Your activity to-dos",
                date,
                block,
                "",
                effective(d, s.optLong("at"))),
            now);
    }
    out.removeIf(
        e ->
            e.at < d.optLong("reminderBaselineAt", 0)
                || now - e.at
                    > (e.type.equals("activity") || e.type.equals("block") ? 120000L : 900000L));
    out.sort(Comparator.comparingLong(e -> e.at));
    return out;
  }

  private static void add(List<Event> out, JSONObject ledger, Event e, long now) {
    if (e.at > now - 24 * 3600000L && !ledger.has(e.key)) out.add(e);
  }

  static List<Event> due(JSONObject d, long now) {
    List<Event> out = new ArrayList<>();
    for (Event e : events(d, now)) if (e.at <= now + 500) out.add(e);
    return out;
  }

  static long next(JSONObject d, long now) {
    long next = Long.MAX_VALUE;
    for (Event e : events(d, now)) next = Math.min(next, Math.max(now + 2500, e.at));
    return next;
  }

  static void mark(JSONObject d, List<Event> events, long now) {
    JSONObject ledger = Engine.object(d, "reminderLedger");
    for (Event e : events) Engine.put(ledger, e.key, now);
    for (String key : Engine.keys(ledger))
      if (ledger.optLong(key) < now - 30L * 24 * 3600000) ledger.remove(key);
    JSONArray s = Engine.array(d, "blockSnoozes");
    for (int i = s.length() - 1; i >= 0; i--)
      if (s.optJSONObject(i).optLong("at") < now - 24 * 3600000L) s.remove(i);
  }
}
