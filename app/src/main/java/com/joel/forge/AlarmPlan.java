package com.joel.forge;

import java.time.*;
import java.util.*;
import org.json.*;

/** Local civil times are converted once using the phone zone, never a fixed UTC offset. */
final class AlarmPlan {
  static final long FRESH_MS = 120000;

  static final class Event {
    final String key, type, title;
    final long at;

    Event(String key, String type, String title, long at) {
      this.key = key;
      this.type = type;
      this.title = title;
      this.at = at;
    }

    JSONObject json() {
      return Engine.obj("key", key, "type", type, "title", title, "at", at);
    }
  }

  static List<Event> events(JSONObject d, long now, ZoneId zone) {
    List<Event> out = new ArrayList<>();
    if (!d.optBoolean("onboarded")) return out;
    LocalDate today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate();
    out.add(
        new Event(
            "refresh",
            "refresh",
            "A new day",
            today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()));
    if (d.optBoolean("sleepEnabled"))
      for (int offset = -2; offset <= 2; offset++) {
        LocalDate night = today.plusDays(offset);
        JSONObject over = Engine.object(d, "sleepOverrides").optJSONObject(night.toString());
        if (over != null ? over.optBoolean("skip") : !Engine.sleepDay(d, night)) continue;
        int start =
            over == null ? d.optInt("sleepStart") : over.optInt("start", d.optInt("sleepStart"));
        int end = over == null ? d.optInt("sleepEnd") : over.optInt("end", d.optInt("sleepEnd"));
        if (start == end) continue;
        long s = night.atTime(start / 60, start % 60).atZone(zone).toInstant().toEpochMilli();
        long e =
            night
                .plusDays(end < start ? 1 : 0)
                .atTime(end / 60, end % 60)
                .atZone(zone)
                .toInstant()
                .toEpochMilli();
        if (d.optBoolean("reminders", true))
          out.add(
              new Event(
                  "winddown:" + night, "winddown", "Sleep Mode starts in 15 minutes", s - 900000));
        out.add(new Event("sleep:" + night, "sleep", "Sleep Mode is active", s));
        out.add(new Event("wake:" + night, "wake", "Your morning routine is ready", e));
      }
    long manual = d.optLong("sleepManualUntil");
    if (manual > now - FRESH_MS
        && out.stream().noneMatch(e -> e.type.equals("wake") && e.at == manual))
      out.add(new Event("manualWake", "wake", "Your sleep session has ended", manual));
    JSONObject f = Engine.object(d, "focus");
    if (f.optBoolean("running"))
      out.add(
          new Event(
              "focusEnd",
              "focusEnd",
              "Your focus session time is complete",
              now + f.optLong("targetMs") - Engine.elapsed(f, now)));
    offer(out, "breakEnd", "Your break is over", d.optLong("breakUntil"));
    JSONObject outing = Engine.object(d, "outing");
    offer(out, "outingStart", "Your adjusted outing plan is active", outing.optLong("start"));
    offer(out, "outingEnd", "Back from your outing? Review what fits now.", outing.optLong("end"));
    long bypass = d.optLong("overrideUntil");
    if (bypass > 0) {
      offer(out, "overrideWarning", "Restrictions resume in 1 minute", bypass - 60000);
      offer(out, "overrideEnd", "FORGE restrictions have resumed", bypass);
    }
    long next = ReminderPlan.next(d, now);
    if (next != Long.MAX_VALUE) out.add(new Event("planner", "planner", "Your day", next));
    out.sort(Comparator.comparingLong(e -> e.at));
    return out;
  }

  private static void offer(List<Event> out, String type, String title, long at) {
    if (at > 0) out.add(new Event(type, type, title, at));
  }

  static boolean current(JSONObject d, String key, String type, long at, long now, ZoneId zone) {
    if (at <= 0 || now < at || now - at > FRESH_MS) return false;
    for (Event e : events(d, now, zone))
      if (e.key.equals(key) && e.type.equals(type) && Math.abs(e.at - at) < 1000) {
        if (type.equals("wake") && Engine.sleeping(d, Instant.ofEpochMilli(now).atZone(zone)))
          return false;
        return true;
      }
    return false;
  }
}
