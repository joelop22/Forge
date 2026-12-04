package com.joel.forge;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import org.json.JSONArray;
import org.json.JSONObject;

/** Time and planning rules. No Android dependency: the same rules drive UI, widgets and guard. */
public final class Engine {
  private Engine() {}

  public static JSONObject obj(Object... pairs) {
    JSONObject o = new JSONObject();
    for (int i = 0; i < pairs.length; i += 2) put(o, (String) pairs[i], pairs[i + 1]);
    return o;
  }

  public static void put(JSONObject o, String key, Object value) {
    try {
      o.put(key, value);
    } catch (Exception e) {
      throw new IllegalArgumentException(key, e);
    }
  }

  public static JSONObject copy(JSONObject o) {
    try {
      return new JSONObject(o.toString());
    } catch (Exception e) {
      throw new IllegalArgumentException(e);
    }
  }

  public static String id() {
    return UUID.randomUUID().toString();
  }

  public static String date() {
    return LocalDate.now().toString();
  }

  public static int minute(LocalTime t) {
    return t.getHour() * 60 + t.getMinute();
  }

  public static String time(int minutes) {
    return LocalTime.of(Math.floorMod(minutes, 1440) / 60, Math.floorMod(minutes, 1440) % 60)
        .format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH));
  }

  public static String duration(long millis) {
    long m = Math.max(0, millis / 60000);
    return m >= 60 ? (m / 60) + "h " + (m % 60) + "m" : m + " min";
  }

  public static JSONObject task(String title, int start, int length, boolean essential) {
    return obj(
        "id",
        id(),
        "title",
        title,
        "start",
        start,
        "duration",
        length,
        "essential",
        essential,
        "status",
        "pending",
        "focusedMs",
        0,
        "goalId",
        "",
        "checklist",
        new JSONArray());
  }

  public static JSONObject defaults() {
    JSONArray base = new JSONArray();
    base.put(task("Morning launch", 420, 20, false));
    base.put(task("20-minute walk", 450, 20, true));
    base.put(task("Breakfast & get ready", 480, 60, false));
    base.put(task("Work", 540, 480, false));
    base.put(task("Unwind", 1080, 30, false));
    base.put(task("Coding practice", 1140, 30, true));
    base.put(task("Dinner", 1170, 45, false));
    base.put(task("Personal project", 1230, 45, false));
    base.put(task("Tidy my desk", 1290, 10, true));
    base.put(task("Evening review", 1335, 10, false));
    JSONObject routines = obj("Workday", base);
    JSONArray weekend = new JSONArray();
    weekend.put(task("Morning launch", 480, 20, false));
    weekend.put(task("Move outdoors", 510, 30, true));
    weekend.put(task("Personal project", 660, 60, true));
    weekend.put(task("Weekly life review", 1200, 15, true));
    weekend.put(task("Evening review", 1335, 10, false));
    put(routines, "Weekend", weekend);
    JSONArray busy = new JSONArray();
    busy.put(task("Morning launch", 420, 10, false));
    busy.put(task("Move for 5 minutes", 480, 5, true));
    busy.put(task("Coding small step", 1200, 5, true));
    busy.put(task("Evening review", 1335, 5, true));
    put(routines, "Busy day", busy);
    try {
      put(routines, "Holiday", new JSONArray(weekend.toString()));
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
    JSONArray rules = new JSONArray();
    rules.put(rule("Treat meal", "limit", 1, "week"));
    rules.put(rule("Exercise", "minimum", 4, "week"));
    rules.put(rule("Coding practice", "minimum", 5, "week"));
    rules.put(rule("Sugary drinks", "limit", 2, "week"));
    return obj(
        "schema",
        1,
        "onboarded",
        false,
        "name",
        "",
        "autoRoutine",
        false,
        "plannerVersion",
        1,
        "reminderBaselineAt",
        System.currentTimeMillis(),
        "todos",
        new JSONArray(),
        "bufferMinutes",
        5,
        "closingEnabled",
        false,
        "closingMinute",
        1260,
        "sleepEnabled",
        false,
        "sleepStart",
        1350,
        "sleepEnd",
        420,
        "sleepDays",
        127,
        "sleepOverrides",
        new JSONObject(),
        "sleepManualUntil",
        0,
        "weekStart",
        1,
        "strict",
        true,
        "reminders",
        true,
        "focusBlock",
        false,
        "allowed",
        new JSONArray().put("com.whatsapp").put("com.spotify.music"),
        "focusAllowed",
        new JSONArray().put("com.whatsapp").put("com.spotify.music"),
        "routines",
        routines,
        "days",
        new JSONObject(),
        "rules",
        rules,
        "ruleLogs",
        new JSONArray(),
        "goals",
        new JSONArray(),
        "inbox",
        new JSONArray(),
        "history",
        new JSONArray(),
        "morning",
        new JSONArray()
            .put("Freshen up")
            .put("Drink water")
            .put("Move or stretch")
            .put("Check today’s priorities"),
        "focus",
        new JSONObject(),
        "outing",
        new JSONObject(),
        "overrideUntil",
        0,
        "overrideWarning",
        0);
  }

  public static JSONObject rule(String name, String kind, int target, String period) {
    return obj(
        "id",
        id(),
        "name",
        name,
        "kind",
        kind,
        "target",
        target,
        "period",
        period,
        "packages",
        new JSONArray());
  }

  public static JSONArray array(JSONObject o, String key) {
    JSONArray a = o.optJSONArray(key);
    if (a == null) {
      a = new JSONArray();
      put(o, key, a);
    }
    return a;
  }

  public static JSONObject object(JSONObject o, String key) {
    JSONObject v = o.optJSONObject(key);
    if (v == null) {
      v = new JSONObject();
      put(o, key, v);
    }
    return v;
  }

  public static List<String> keys(JSONObject o) {
    List<String> result = new ArrayList<>();
    Iterator<String> iterator = o.keys();
    while (iterator.hasNext()) result.add(iterator.next());
    return result;
  }

  public static JSONObject day(JSONObject d, LocalDate date) {
    JSONObject days = object(d, "days");
    String key = date.toString();
    JSONObject day = days.optJSONObject(key);
    if (day == null) {
      String routine =
          d.optInt("scheduleVersion") >= 1
              ? Schedules.assigned(d, date)
              : d.optBoolean("autoRoutine", false)
                  ? (date.getDayOfWeek().getValue() >= 6 ? "Weekend" : "Workday")
                  : "Your plan";
      JSONArray scheduled =
          d.optInt("scheduleVersion") >= 1
              ? Schedules.instantiate(d, routine)
              : instantiate(d, routine);
      JSONArray recurring = array(d, "recurring");
      for (int i = 0; i < recurring.length(); i++) {
        JSONObject r = recurring.optJSONObject(i);
        if (r != null
            && (r.optString("repeatFrom").isEmpty()
                || !date.isBefore(LocalDate.parse(r.optString("repeatFrom"))))) {
          if ((r.optInt("repeatDays") & (1 << (date.getDayOfWeek().getValue() - 1))) == 0) continue;
          String meal = Schedules.slot(r);
          boolean duplicateMeal = false;
          if (!meal.isEmpty())
            for (int j = 0; j < scheduled.length(); j++)
              if (meal.equals(Schedules.slot(scheduled.optJSONObject(j)))) duplicateMeal = true;
          if (duplicateMeal) continue;
          JSONObject t = copy(r);
          put(t, "id", id());
          put(t, "status", "pending");
          put(t, "focusedMs", 0);
          int essentials = 0;
          for (int j = 0; j < scheduled.length(); j++)
            if (scheduled.optJSONObject(j).optBoolean("essential")) essentials++;
          if (essentials >= 3) put(t, "essential", false);
          scheduled.put(t);
        }
      }
      day =
          obj(
              "routine",
              routine,
              "adjusted",
              false,
              "committed",
              false,
              "tasks",
              scheduled,
              "morningDone",
              new JSONArray(),
              "review",
              new JSONObject());
      put(days, key, day);
      if (d.optInt("scheduleVersion") >= 1) {
        put(day, "routine", routine.isEmpty() ? "Your plan" : routine);
        put(day, "scheduleManaged", true);
        put(day, "scheduleRevision", d.optInt("scheduleRevision", 1));
      }
    }
    Schedules.refresh(d, date, day);
    return day;
  }

  public static JSONArray instantiate(JSONObject d, String name) {
    JSONArray from = object(d, "routines").optJSONArray(name), result = new JSONArray();
    if (from != null)
      for (int i = 0; i < from.length(); i++) {
        JSONObject t = copy(from.optJSONObject(i));
        put(t, "id", id());
        put(t, "status", "pending");
        put(t, "focusedMs", 0);
        put(t, "checklistDone", new JSONArray());
        result.put(t);
      }
    return result;
  }

  public static void applyRoutine(JSONObject d, LocalDate date, String name, long now) {
    JSONObject day = day(d, date);
    JSONArray old = array(day, "tasks"), fresh = instantiate(d, name);
    for (int i = 0; i < old.length(); i++) {
      JSONObject t = old.optJSONObject(i);
      if (!"pending".equals(t.optString("status"))) {
        for (int j = fresh.length() - 1; j >= 0; j--)
          if (fresh.optJSONObject(j).optString("title").equals(t.optString("title")))
            fresh.remove(j);
        fresh.put(t);
      } else {
        history(
            d,
            "Routine change replaced pending activity: "
                + t.optString("title")
                + " · "
                + time(t.optInt("start")),
            now);
      }
    }
    int essential = 0;
    for (int i = 0; i < fresh.length(); i++)
      if (!"pending".equals(fresh.optJSONObject(i).optString("status"))
          && fresh.optJSONObject(i).optBoolean("essential")) essential++;
    for (int i = 0; i < fresh.length(); i++) {
      JSONObject t = fresh.optJSONObject(i);
      if ("pending".equals(t.optString("status")) && t.optBoolean("essential") && ++essential > 3)
        put(t, "essential", false);
    }
    put(day, "tasks", fresh);
    put(day, "routine", name);
    put(day, "adjusted", true);
    history(d, "Changed routine for " + date + " to " + name, now);
  }

  public static void addRecurring(JSONObject d, JSONObject task, int mask, LocalDate from) {
    JSONObject recurring = copy(task);
    put(recurring, "repeatDays", mask);
    put(recurring, "recurringId", task.optString("id"));
    put(recurring, "repeatFrom", from.toString());
    JSONArray a = array(d, "recurring");
    for (int i = a.length() - 1; i >= 0; i--)
      if (a.optJSONObject(i).optString("id").equals(task.optString("id"))) a.remove(i);
    a.put(recurring);
    for (String key : keys(object(d, "days"))) {
      LocalDate date = LocalDate.parse(key);
      if (!date.isAfter(from) || (mask & (1 << (date.getDayOfWeek().getValue() - 1))) == 0)
        continue;
      JSONArray tasks = array(day(d, date), "tasks");
      boolean exists = false;
      int essentials = 0;
      for (int i = 0; i < tasks.length(); i++) {
        JSONObject t = tasks.optJSONObject(i);
        if (task.optString("id").equals(t.optString("recurringId"))) exists = true;
        if (t.optBoolean("essential")) essentials++;
      }
      if (!exists) {
        JSONObject t = copy(recurring);
        put(t, "id", id());
        put(t, "status", "pending");
        put(t, "focusedMs", 0);
        if (essentials >= 3) put(t, "essential", false);
        tasks.put(t);
      }
    }
  }

  public static List<JSONObject> tasks(JSONObject d, LocalDate date) {
    JSONArray a = array(day(d, date), "tasks");
    List<JSONObject> list = new ArrayList<>();
    for (int i = 0; i < a.length(); i++) {
      JSONObject t = a.optJSONObject(i);
      if (t != null) list.add(t);
    }
    list.sort(Comparator.comparingInt(t -> t.optInt("start")));
    return list;
  }

  public static JSONObject findTask(JSONObject d, String date, String id) {
    if (date.isEmpty() || id.isEmpty()) return null;
    JSONObject day = object(d, "days").optJSONObject(date);
    if (day == null) return null;
    JSONArray a = array(day, "tasks");
    for (int i = 0; i < a.length(); i++) {
      JSONObject t = a.optJSONObject(i);
      if (t != null && id.equals(t.optString("id"))) return t;
    }
    return null;
  }

  public static boolean actionable(JSONObject t) {
    if (t == null) return false;
    return !Arrays.asList("done", "excused", "moved").contains(t.optString("status"));
  }

  public static JSONObject current(JSONObject d, LocalDateTime now) {
    JSONObject f = object(d, "focus");
    JSONObject active = findTask(d, f.optString("date"), f.optString("taskId"));
    if (active != null && actionable(active)) return active;
    long epoch = now.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    for (JSONObject t : tasks(d, now.toLocalDate()))
      if ("running".equals(t.optString("status"))
          && t.optLong("actualStartedAt") > 0
          && epoch < t.optLong("actualStartedAt") + t.optInt("duration") * 60000L) return t;
    int minute = minute(now.toLocalTime());
    JSONObject next = null, overdue = null;
    for (JSONObject t : tasks(d, now.toLocalDate())) {
      if (!actionable(t)) continue;
      int start = t.optInt("start");
      if (start <= minute && start + t.optInt("duration") > minute) return t;
      if (start > minute && next == null) next = t;
      if (start <= minute) overdue = t;
    }
    return next != null ? next : overdue;
  }

  public static JSONObject next(JSONObject d, LocalDateTime now, String currentId) {
    int min = minute(now.toLocalTime());
    for (JSONObject t : tasks(d, now.toLocalDate()))
      if (actionable(t) && !currentId.equals(t.optString("id")) && t.optInt("start") >= min)
        return t;
    return null;
  }

  public static String status(JSONObject d, JSONObject t, LocalDateTime now) {
    String s = t.optString("status", "pending");
    if ("pending".equals(s)) {
      if (t.optInt("start") + t.optInt("duration") <= minute(now.toLocalTime())) return "Missed";
      return t.optInt("start") > minute(now.toLocalTime()) ? "Upcoming" : "Not started";
    }
    if ("done".equals(s)) return "Completed";
    if ("moved".equals(s)) return "Rescheduled";
    if ("small".equals(s)) return "Small step";
    return s.substring(0, 1).toUpperCase(Locale.ENGLISH) + s.substring(1);
  }

  public static long elapsed(JSONObject focus, long now) {
    return Math.max(0, focus.optLong("elapsedMs"))
        + (focus.optBoolean("running") ? Math.max(0, now - focus.optLong("since", now)) : 0);
  }

  public static void settleFocus(JSONObject d, long now) {
    JSONObject f = object(d, "focus");
    if (f.optString("taskId").isEmpty()) return;
    JSONObject t = findTask(d, f.optString("date"), f.optString("taskId"));
    if (t != null) {
      put(t, "focusedMs", t.optLong("focusedMs") + elapsed(f, now));
      if ("running".equals(t.optString("status"))) put(t, "status", "paused");
    }
    put(d, "focus", new JSONObject());
  }

  public static void startFocus(JSONObject d, String date, String id, boolean small, long now) {
    JSONObject existing = object(d, "focus");
    if (id.equals(existing.optString("taskId")) && date.equals(existing.optString("date"))) {
      if (!existing.optBoolean("running")) {
        put(existing, "running", true);
        put(existing, "since", now);
        JSONObject t = findTask(d, date, id);
        if (t != null) put(t, "status", "running");
      }
      return;
    }
    settleFocus(d, now);
    JSONObject t = findTask(d, date, id);
    if (!actionable(t)) return;
    put(t, "status", "running");
    put(
        d,
        "focus",
        obj(
            "taskId",
            id,
            "date",
            date,
            "elapsedMs",
            0,
            "running",
            true,
            "since",
            now,
            "targetMs",
            small ? 300000 : t.optInt("duration") * 60000L,
            "small",
            small));
    history(d, "Started " + (small ? "a small step: " : "") + t.optString("title"), now);
  }

  public static void pauseFocus(JSONObject d, long now) {
    JSONObject f = object(d, "focus");
    put(f, "elapsedMs", elapsed(f, now));
    put(f, "running", false);
    put(f, "since", now);
    JSONObject t = findTask(d, f.optString("date"), f.optString("taskId"));
    if (t != null) put(t, "status", "paused");
  }

  public static void complete(JSONObject d, String date, String id, long now) {
    JSONObject t = findTask(d, date, id);
    if (t == null) return;
    JSONObject f = object(d, "focus");
    boolean small = id.equals(f.optString("taskId")) && f.optBoolean("small");
    if (id.equals(f.optString("taskId"))) settleFocus(d, now);
    put(t, "status", small ? "small" : "done");
    put(t, "completedAt", now);
    history(d, (small ? "Small step: " : "Completed: ") + t.optString("title"), now);
  }

  public static void history(JSONObject d, String text, long now) {
    JSONArray a = array(d, "history");
    a.put(obj("text", text, "at", now));
    while (a.length() > 1500) a.remove(0);
  }

  public static int[] essentialCounts(JSONObject d, LocalDate date) {
    int done = 0, total = 0;
    for (JSONObject t : tasks(d, date))
      if (t.optBoolean("essential")) {
        total++;
        if ("done".equals(t.optString("status"))) done++;
      }
    return new int[] {done, total};
  }

  public static boolean sleepDay(JSONObject d, LocalDate night) {
    return (d.optInt("sleepDays", 127) & (1 << (night.getDayOfWeek().getValue() - 1))) != 0;
  }

  /** Start/end epoch millis of the active overnight session; end belongs to its start day. */
  public static long[] sleepWindow(JSONObject d, ZonedDateTime now) {
    long epoch = now.toInstant().toEpochMilli();
    if (d.optLong("sleepManualUntil") > epoch)
      return new long[] {epoch, d.optLong("sleepManualUntil")};
    if (!d.optBoolean("sleepEnabled")) return null;
    for (int ago = 0; ago <= 1; ago++) {
      LocalDate night = now.toLocalDate().minusDays(ago);
      JSONObject override = object(d, "sleepOverrides").optJSONObject(night.toString());
      if (override != null && override.optBoolean("skip")) continue;
      if (override == null && !sleepDay(d, night)) continue;
      int start =
          override != null
              ? override.optInt("start", d.optInt("sleepStart"))
              : d.optInt("sleepStart");
      int end =
          override != null ? override.optInt("end", d.optInt("sleepEnd")) : d.optInt("sleepEnd");
      if (start == end) continue;
      ZonedDateTime s =
          night.atStartOfDay(now.getZone()).withHour(start / 60).withMinute(start % 60);
      LocalDate endDay = end < start ? night.plusDays(1) : night;
      ZonedDateTime e = endDay.atStartOfDay(now.getZone()).withHour(end / 60).withMinute(end % 60);
      if (!now.isBefore(s) && now.isBefore(e))
        return new long[] {s.toInstant().toEpochMilli(), e.toInstant().toEpochMilli()};
    }
    return null;
  }

  public static boolean sleeping(JSONObject d, ZonedDateTime now) {
    return sleepWindow(d, now) != null;
  }

  public static boolean bypass(JSONObject d, long now) {
    return d.optLong("overrideUntil") > now;
  }

  public static void emergency(JSONObject d, long now) {
    put(d, "overrideUntil", now + 15 * 60000L);
    put(d, "overrideWarning", 0);
    history(d, "Emergency access enabled (no penalty)", now);
  }

  public static boolean outing(JSONObject d, long now) {
    JSONObject o = object(d, "outing");
    return o.optLong("start") <= now && o.optLong("end") > now;
  }

  public static LocalDate periodStart(JSONObject d, JSONObject rule, LocalDate date) {
    if ("day".equals(rule.optString("period"))) return date;
    int first = d.optInt("weekStart", 1);
    if (first < 1 || first > 7) first = 1;
    return date.with(TemporalAdjusters.previousOrSame(DayOfWeek.of(first)));
  }

  public static int ruleCount(JSONObject d, JSONObject rule, LocalDate date) {
    LocalDate start = periodStart(d, rule, date),
        end = "day".equals(rule.optString("period")) ? start.plusDays(1) : start.plusDays(7);
    int sum = 0;
    Set<String> distinct = new HashSet<>();
    JSONArray logs = array(d, "ruleLogs");
    for (int i = 0; i < logs.length(); i++) {
      JSONObject log = logs.optJSONObject(i);
      if (log == null || !rule.optString("id").equals(log.optString("ruleId"))) continue;
      try {
        LocalDate ld = LocalDate.parse(log.optString("date"));
        if (!ld.isBefore(start) && ld.isBefore(end)) {
          sum += log.optInt("amount", 1);
          distinct.add(ld.toString());
        }
      } catch (Exception ignored) {
      }
    }
    return "minimum".equals(rule.optString("kind")) ? distinct.size() : sum;
  }

  public static void logRule(JSONObject d, String ruleId, LocalDate date) {
    array(d, "ruleLogs")
        .put(
            obj(
                "id",
                id(),
                "ruleId",
                ruleId,
                "date",
                date.toString(),
                "amount",
                1,
                "at",
                System.currentTimeMillis()));
  }

  public static void moveTomorrow(
      JSONObject d, JSONObject t, LocalDate from, String reason, long now) {
    if (!actionable(t)) return;
    JSONObject tomorrow = day(d, from.plusDays(1));
    JSONArray dest = array(tomorrow, "tasks");
    JSONObject match = null;
    for (int i = 0; i < dest.length(); i++) {
      JSONObject x = dest.optJSONObject(i);
      if (x != null
          && x.optString("title").equals(t.optString("title"))
          && "pending".equals(x.optString("status"))) {
        match = x;
        break;
      }
    }
    if (match == null) {
      JSONObject n = copy(t);
      put(n, "id", id());
      put(n, "status", "pending");
      put(n, "focusedMs", 0);
      put(n, "movedFrom", from.toString());
      dest.put(n);
    } else put(match, "movedFrom", from.toString());
    JSONObject f = object(d, "focus");
    if (t.optString("id").equals(f.optString("taskId"))) settleFocus(d, now);
    put(t, "status", "moved");
    put(t, "reason", reason);
    put(day(d, from), "adjusted", true);
    history(d, "Moved to tomorrow: " + t.optString("title") + " · " + reason, now);
  }

  public static List<JSONObject> affected(JSONObject d, LocalDate date, int start, int end) {
    List<JSONObject> list = new ArrayList<>();
    for (JSONObject t : tasks(d, date))
      if (actionable(t)
          && t.optInt("start") < end
          && t.optInt("start") + t.optInt("duration") > start) list.add(t);
    return list;
  }

  public static void exception(
      JSONObject d,
      LocalDate date,
      int start,
      int end,
      String reason,
      Map<String, String> actions,
      long now) {
    List<JSONObject> impacted = affected(d, date, start, Math.min(1440, end));
    Set<String> tomorrowIds = new HashSet<>();
    if (end > 1440)
      for (JSONObject t : affected(d, date.plusDays(1), 0, end - 1440)) {
        impacted.add(t);
        tomorrowIds.add(t.optString("id"));
      }
    for (JSONObject t : impacted) {
      LocalDate taskDate = tomorrowIds.contains(t.optString("id")) ? date.plusDays(1) : date;
      String action = actions.getOrDefault(t.optString("id"), "keep");
      if ("move".equals(action)) moveTomorrow(d, t, taskDate, reason, now);
      if ("excuse".equals(action)) {
        if (t.optString("id").equals(object(d, "focus").optString("taskId"))) settleFocus(d, now);
        put(t, "status", "excused");
        put(t, "reason", reason);
      }
      if ("shorten".equals(action)) {
        if (end >= 1440 && !taskDate.isAfter(date)) {
          JSONObject n = copy(t);
          put(n, "id", id());
          put(n, "duration", 5);
          put(n, "start", end - 1440);
          put(n, "status", "pending");
          array(day(d, date.plusDays(1)), "tasks").put(n);
          put(t, "status", "moved");
          put(t, "reason", reason);
        } else {
          put(t, "duration", 5);
          put(t, "start", Math.max(end % 1440, t.optInt("start")));
        }
      }
      put(day(d, taskDate), "adjusted", true);
    }
    put(day(d, date), "adjusted", true);
    long begins =
        date.atStartOfDay(ZoneId.systemDefault()).plusMinutes(start).toInstant().toEpochMilli();
    long ends =
        date.atStartOfDay(ZoneId.systemDefault()).plusMinutes(end).toInstant().toEpochMilli();
    put(
        d,
        "outing",
        obj(
            "start",
            begins,
            "end",
            ends,
            "reason",
            reason,
            "date",
            date.toString(),
            "actions",
            new JSONObject(actions)));
    if (outing(d, now) && object(d, "focus").optBoolean("running")) pauseFocus(d, now);
    history(d, "Day adjusted: " + reason + " · " + time(start) + "–" + time(end), now);
  }

  /** Non-mutating recovery proposal: essentials first; optional work never spills past bedtime. */
  public static JSONArray recovery(JSONObject d, LocalDateTime now) {
    List<JSONObject> candidates = new ArrayList<>();
    for (JSONObject t : tasks(d, now.toLocalDate())) if (actionable(t)) candidates.add(t);
    candidates.sort(
        Comparator.<JSONObject>comparingInt(t -> t.optBoolean("essential") ? 0 : 1)
            .thenComparingInt(t -> t.optInt("start")));
    int cursor = minute(now.toLocalTime()) + 5, limit = d.optInt("sleepStart", 1350);
    if (sleeping(d, now.atZone(ZoneId.systemDefault()))) limit = cursor;
    else if (limit <= cursor) limit = 1440;
    JSONArray proposed = new JSONArray();
    for (JSONObject t : candidates) {
      int length = t.optInt("duration");
      boolean fits = cursor + length <= limit;
      proposed.put(
          obj(
              "id",
              t.optString("id"),
              "title",
              t.optString("title"),
              "start",
              cursor,
              "duration",
              length,
              "action",
              fits ? "reschedule" : "move"));
      if (fits) cursor += length + 5;
    }
    return proposed;
  }

  public static void applyRecovery(JSONObject d, LocalDate date, JSONArray proposal, long now) {
    settleFocus(d, now);
    for (int i = 0; i < proposal.length(); i++) {
      JSONObject p = proposal.optJSONObject(i);
      JSONObject t = findTask(d, date.toString(), p.optString("id"));
      if (!actionable(t)) continue;
      if ("move".equals(p.optString("action")))
        moveTomorrow(d, t, date, "Remaining day adjusted", now);
      else {
        put(t, "start", p.optInt("start"));
        put(t, "duration", p.optInt("duration"));
        put(t, "status", "pending");
      }
    }
    put(day(d, date), "adjusted", true);
    history(d, "Applied a recovery plan", now);
  }

  public static void validate(JSONObject d) {
    if (d.optInt("schema") != 1) throw new IllegalArgumentException("Unsupported backup version");
    Schedules.validate(d);
    if (d.optJSONObject("days") == null
        || d.optJSONObject("routines") == null
        || d.optJSONArray("rules") == null)
      throw new IllegalArgumentException("This is not a FORGE backup");
    for (String key : Arrays.asList("sleepStart", "sleepEnd"))
      if (d.optInt(key, -1) < 0 || d.optInt(key) > 1439)
        throw new IllegalArgumentException("Invalid bedtime settings");
    if (d.optInt("sleepStart") == d.optInt("sleepEnd"))
      throw new IllegalArgumentException("Wake-up time must differ from bedtime");
    if (d.optInt("weekStart", 0) < 1 || d.optInt("weekStart") > 7)
      throw new IllegalArgumentException("Invalid weekly reset day");
    if (d.optInt("sleepDays", -1) < 0 || d.optInt("sleepDays") > 127)
      throw new IllegalArgumentException("Invalid sleep days");
    for (String key : Arrays.asList("allowed", "focusAllowed")) {
      JSONArray a = array(d, key);
      for (int i = 0; i < a.length(); i++)
        if (!(a.opt(i) instanceof String)) throw new IllegalArgumentException("Invalid app list");
    }
    JSONArray rules = array(d, "rules");
    for (int i = 0; i < rules.length(); i++) {
      JSONObject r = rules.optJSONObject(i);
      if (r == null
          || r.optString("id").isEmpty()
          || r.optString("name").trim().isEmpty()
          || !Arrays.asList("limit", "minimum", "screen").contains(r.optString("kind"))
          || r.optInt("target", 0) < 1
          || r.optInt("target") > 1440
          || !Arrays.asList("day", "week").contains(r.optString("period")))
        throw new IllegalArgumentException("Invalid rule in backup");
    }
    JSONArray goals = array(d, "goals");
    for (int i = 0; i < goals.length(); i++) {
      JSONObject g = goals.optJSONObject(i);
      if (g == null || g.optString("id").isEmpty() || g.optString("title").isEmpty())
        throw new IllegalArgumentException("Invalid goal in backup");
      JSONArray milestones = array(g, "milestones");
      for (int j = 0; j < milestones.length(); j++)
        if (milestones.optJSONObject(j) == null
            || milestones.optJSONObject(j).optString("id").isEmpty())
          throw new IllegalArgumentException("Invalid milestone");
    }
    Set<String> todoIds = new HashSet<>();
    if (array(d, "todos").length() > 5000)
      throw new IllegalArgumentException("Too many to-dos in backup");
    for (int i = 0; i < array(d, "todos").length(); i++) {
      JSONObject t = array(d, "todos").optJSONObject(i);
      Planner.validateTodo(t);
      if (!todoIds.add(t.optString("id")))
        throw new IllegalArgumentException("Duplicate to-do ID in backup");
    }
    for (String date : keys(object(d, "mealPlans"))) {
      LocalDate.parse(date);
      JSONObject meals = object(d, "mealPlans").optJSONObject(date);
      if (meals == null) throw new IllegalArgumentException("Invalid meal plan");
      for (String slot : Meals.SLOTS)
        if (meals.has(slot)) Meals.validateMeal(meals.optJSONObject(slot));
    }
    for (String date : keys(object(d, "days"))) {
      LocalDate.parse(date);
      JSONArray tasks = array(object(d, "days").optJSONObject(date), "tasks");
      if (tasks.length() > 200)
        throw new IllegalArgumentException("Too many activities in one day");
      for (int i = 0; i < tasks.length(); i++) validateTask(tasks.optJSONObject(i));
    }
    for (String name : keys(object(d, "routines"))) {
      JSONArray a = object(d, "routines").optJSONArray(name);
      if (a == null) throw new IllegalArgumentException("Invalid routine");
      for (int i = 0; i < a.length(); i++) validateTask(a.optJSONObject(i));
    }
  }

  public static void validateTask(JSONObject t) {
    if (t == null
        || t.optString("id").isEmpty()
        || t.optString("title").trim().isEmpty()
        || t.optString("title").length() > 160)
      throw new IllegalArgumentException("Invalid activity");
    int s = t.optInt("start", -1), len = t.optInt("duration", 0);
    if (s < 0 || s > 1439 || len < 1 || s + len > 1440)
      throw new IllegalArgumentException("Activity must fit within one day");
  }
}
