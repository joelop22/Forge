package com.joel.forge;

import java.time.*;
import java.util.*;
import org.json.*;

/** Reusable routines and explicit day overrides share stable activity IDs. */
final class Schedules {
  static JSONArray copy(JSONArray a) {
    try {
      return new JSONArray(a.toString());
    } catch (JSONException e) {
      throw new IllegalArgumentException(e);
    }
  }

  static void migrate(JSONObject d) {
    if (d.optInt("scheduleVersion") >= 1) return;
    JSONObject routines = Engine.object(d, "routines");
    JSONObject samples = Engine.object(Engine.defaults(), "routines");
    for (String name : Engine.keys(samples)) {
      JSONArray old = routines.optJSONArray(name), sample = samples.optJSONArray(name);
      boolean same = old != null && old.length() == sample.length();
      if (same)
        for (int i = 0; i < old.length(); i++) {
          JSONObject x = old.optJSONObject(i), y = sample.optJSONObject(i);
          if (x == null
              || !x.optString("title").equals(y.optString("title"))
              || x.optInt("start") != y.optInt("start")
              || x.optInt("duration") != y.optInt("duration")
              || x.optBoolean("essential") != y.optBoolean("essential")
              || !x.optString("goalId").isEmpty()
              || Engine.array(x, "checklist").length() > 0) same = false;
        }
      if (same) routines.remove(name);
    }
    for (String name : new String[] {"Weekdays", "Weekend", "Holiday", "Busy day"})
      if (!routines.has(name)) Engine.put(routines, name, new JSONArray());
    for (String date : Engine.keys(Engine.object(d, "days"))) {
      JSONObject day = Engine.object(d, "days").optJSONObject(date);
      if (Engine.array(day, "tasks").length() > 0) Engine.put(day, "dayEdited", true);
    }
    Engine.put(d, "scheduleVersion", 1);
    Engine.put(d, "scheduleRevision", 1);
    if (!d.has("advanceReminderMinutes")) Engine.put(d, "advanceReminderMinutes", 5);
    if (!d.has("lockscreenReminders")) Engine.put(d, "lockscreenReminders", true);
    Engine.put(d, "autoRoutine", false);
  }

  static JSONObject mealTimes(JSONObject d) {
    JSONObject times = Engine.object(d, "mealTimes");
    for (String slot : Meals.SLOTS)
      if (!times.has(slot))
        Engine.put(
            times,
            slot,
            Engine.obj("enabled", false, "start", -1, "duration", 30, "reminder", true));
    return times;
  }

  static String slot(JSONObject task) {
    if (task == null) return "";
    for (String slot : Meals.SLOTS)
      if (slot.equals(task.optString("mealSlot"))
          || slot.equalsIgnoreCase(task.optString("title").trim())
          || task.optString("title").startsWith(slot + " · ")) return slot;
    return "";
  }

  static String assigned(JSONObject d, LocalDate date) {
    String name = Engine.object(d, "weekSchedules").optString("" + date.getDayOfWeek().getValue());
    return Engine.object(d, "routines").has(name) ? name : "";
  }

  static JSONObject meta(JSONObject d, String name) {
    return Engine.object(Engine.object(d, "scheduleMeta"), name);
  }

  static JSONArray templateTasks(JSONObject d, String name) {
    JSONArray raw = Engine.object(d, "routines").optJSONArray(name);
    JSONArray result = raw == null ? new JSONArray() : copy(raw);
    JSONObject m = meta(d, name);
    if (m.optBoolean("useMealDefaults", true)) {
      JSONObject times = mealTimes(d);
      for (String slot : Meals.SLOTS) {
        boolean exists = false;
        for (int i = 0; i < result.length(); i++)
          if (slot.equals(slot(result.optJSONObject(i)))) exists = true;
        JSONArray disabled = Engine.array(m, "disabledMeals");
        for (int i = 0; i < disabled.length(); i++)
          if (slot.equals(disabled.optString(i))) exists = true;
        JSONObject t = times.optJSONObject(slot);
        if (!exists && t.optBoolean("enabled") && t.optInt("start", -1) >= 0) {
          JSONObject task = Engine.task(slot, t.optInt("start"), t.optInt("duration", 30), false);
          Engine.put(task, "id", "meal:" + slot);
          Engine.put(task, "mealSlot", slot);
          Engine.put(task, "defaultMeal", true);
          Engine.put(task, "reminder", t.optBoolean("reminder", true));
          result.put(task);
        }
      }
    }
    return result;
  }

  static JSONArray instantiate(JSONObject d, String name) {
    JSONArray tasks = templateTasks(d, name);
    for (int i = 0; i < tasks.length(); i++) {
      JSONObject t = tasks.optJSONObject(i);
      String slot = slot(t);
      String id = slot.isEmpty() ? "schedule:" + t.optString("id") : "meal:" + slot;
      Engine.put(t, "id", id);
      Engine.put(t, "status", "pending");
      Engine.put(t, "focusedMs", 0);
      Engine.put(t, "checklistDone", new JSONArray());
      if (!slot.isEmpty()) Engine.put(t, "mealSlot", slot);
      Engine.put(t, "scheduleTask", true);
    }
    return tasks;
  }

  static boolean protectedTask(JSONObject d, JSONObject t) {
    return !"pending".equals(t.optString("status"))
        || t.optLong("focusedMs") > 0
        || t.optString("id").equals(Engine.object(d, "focus").optString("taskId"));
  }

  static void refresh(JSONObject d, LocalDate date, JSONObject day) {
    if (d.optInt("scheduleVersion") < 1
        || date.isBefore(LocalDate.now())
        || day.optBoolean("dayEdited")
        || day.optBoolean("adjusted")
        || day.optBoolean("committed")) return;
    JSONArray old = Engine.array(day, "tasks");
    if (!day.optBoolean("scheduleManaged") && old.length() > 0) return;
    int revision = d.optInt("scheduleRevision", 1);
    if (day.optBoolean("scheduleManaged") && day.optInt("scheduleRevision") == revision) return;
    String name = assigned(d, date);
    JSONArray fresh = instantiate(d, name);
    mergeProtected(d, date, old, fresh, true);
    Engine.put(day, "tasks", fresh);
    Engine.put(day, "routine", name.isEmpty() ? "Your plan" : name);
    Engine.put(day, "scheduleManaged", true);
    Engine.put(day, "scheduleRevision", revision);
  }

  static void mergeProtected(
      JSONObject d, LocalDate date, JSONArray old, JSONArray fresh, boolean keepExtras) {
    for (int i = 0; i < old.length(); i++) {
      JSONObject t = old.optJSONObject(i);
      boolean linked = !Planner.todos(d, date.toString(), t.optString("id"), true).isEmpty();
      if (protectedTask(d, t) || linked || (keepExtras && !t.optBoolean("scheduleTask"))) {
        for (int j = fresh.length() - 1; j >= 0; j--) {
          JSONObject n = fresh.optJSONObject(j);
          if (n.optString("id").equals(t.optString("id"))
              || (!slot(t).isEmpty() && slot(t).equals(slot(n)))) fresh.remove(j);
        }
        fresh.put(t);
      }
    }
    int essentials = 0;
    for (int i = 0; i < fresh.length(); i++)
      if (fresh.optJSONObject(i).optBoolean("essential")) {
        if (++essentials > 3) Engine.put(fresh.optJSONObject(i), "essential", false);
      }
  }

  static void changed(JSONObject d) {
    Engine.put(d, "scheduleRevision", d.optInt("scheduleRevision", 1) + 1);
    for (String date : Engine.keys(Engine.object(d, "days")))
      refresh(d, LocalDate.parse(date), Engine.object(d, "days").optJSONObject(date));
  }

  static void validateTasks(JSONArray tasks) {
    if (tasks.length() > 200) throw new IllegalArgumentException("Use up to 200 activities.");
    Set<String> ids = new HashSet<>(), meals = new HashSet<>();
    int essentials = 0;
    for (int i = 0; i < tasks.length(); i++) {
      JSONObject t = tasks.optJSONObject(i);
      Engine.validateTask(t);
      if (!ids.add(t.optString("id"))) throw new IllegalArgumentException("Duplicate activity.");
      String slot = slot(t);
      if (!slot.isEmpty() && !meals.add(slot))
        throw new IllegalArgumentException(
            "Only one " + slot.toLowerCase(Locale.ROOT) + " slot is allowed.");
      if (t.optBoolean("essential") && ++essentials > 3)
        throw new IllegalArgumentException("Choose up to three essentials.");
    }
  }

  static String overlaps(JSONArray tasks) {
    List<JSONObject> sorted = new ArrayList<>();
    for (int i = 0; i < tasks.length(); i++)
      if (Engine.actionable(tasks.optJSONObject(i))) sorted.add(tasks.optJSONObject(i));
    sorted.sort(Comparator.comparingInt(t -> t.optInt("start")));
    for (int i = 0; i < sorted.size(); i++)
      for (int j = i + 1; j < sorted.size(); j++) {
        JSONObject x = sorted.get(i), y = sorted.get(j);
        if (y.optInt("start") < x.optInt("start") + x.optInt("duration"))
          return x.optString("title")
              + " overlaps with "
              + y.optString("title")
              + ". Save these times anyway?";
      }
    return "";
  }

  static void saveTemplate(
      JSONObject d, String oldName, String name, JSONArray tasks, JSONObject metadata, int mask) {
    name = name.trim();
    if (name.isEmpty() || name.length() > 60)
      throw new IllegalArgumentException("Enter a schedule name (up to 60 characters).");
    JSONObject routines = Engine.object(d, "routines");
    if (!name.equals(oldName) && routines.has(name))
      throw new IllegalArgumentException("That schedule name already exists.");
    validateTasks(tasks);
    if (mask < 0 || mask > 127) throw new IllegalArgumentException("Choose valid weekdays.");
    if (oldName != null && !oldName.equals(name)) {
      routines.remove(oldName);
      Engine.object(d, "scheduleMeta").remove(oldName);
    }
    Engine.put(routines, name, copy(tasks));
    Engine.put(Engine.object(d, "scheduleMeta"), name, Engine.copy(metadata));
    JSONObject week = Engine.object(d, "weekSchedules");
    for (int day = 1; day <= 7; day++) {
      String k = "" + day;
      if ((mask & (1 << (day - 1))) != 0) Engine.put(week, k, name);
      else if (week.optString(k).equals(oldName) || week.optString(k).equals(name)) week.remove(k);
    }
    changed(d);
  }

  static void deleteTemplate(JSONObject d, String name) {
    Engine.object(d, "routines").remove(name);
    Engine.object(d, "scheduleMeta").remove(name);
    JSONObject week = Engine.object(d, "weekSchedules");
    for (String k : Engine.keys(week)) if (name.equals(week.optString(k))) week.remove(k);
    changed(d);
  }

  static void saveDay(JSONObject d, LocalDate date, JSONArray tasks, String expected) {
    JSONObject day = Engine.day(d, date);
    if (!Engine.array(day, "tasks").toString().equals(expected))
      throw new IllegalArgumentException(
          "This day changed while you were editing. Reopen Edit to use the latest plan.");
    validateTasks(tasks);
    JSONArray old = Engine.array(day, "tasks");
    for (int i = 0; i < old.length(); i++) {
      JSONObject t = old.optJSONObject(i);
      if (!protectedTask(d, t)) continue;
      boolean same = false;
      for (int j = 0; j < tasks.length(); j++)
        if (tasks.optJSONObject(j).toString().equals(t.toString())) same = true;
      if (!same)
        throw new IllegalArgumentException(
            "Completed or started activities stay in history. Stop focus before editing.");
    }
    Set<String> retained = new HashSet<>();
    for (int i = 0; i < tasks.length(); i++) retained.add(tasks.optJSONObject(i).optString("id"));
    for (JSONObject todo : Planner.todos(d, date.toString(), null, true))
      if (!todo.optString("blockId").isEmpty() && !retained.contains(todo.optString("blockId")))
        Engine.put(todo, "blockId", "");
    Engine.put(day, "tasks", copy(tasks));
    Engine.put(day, "dayEdited", true);
    Engine.put(day, "adjusted", true);
    Engine.history(d, "Edited plan for " + date, System.currentTimeMillis());
  }

  static void useForDay(JSONObject d, LocalDate date, String name) {
    if (!Engine.object(d, "routines").has(name))
      throw new IllegalArgumentException("Schedule no longer exists.");
    JSONObject day = Engine.day(d, date);
    JSONArray fresh = instantiate(d, name);
    mergeProtected(d, date, Engine.array(day, "tasks"), fresh, false);
    Engine.put(day, "tasks", fresh);
    Engine.put(day, "routine", name);
    Engine.put(day, "dayEdited", true);
    Engine.put(day, "adjusted", true);
    Engine.history(d, "Used " + name + " for " + date + " only", System.currentTimeMillis());
  }

  static void saveMealTimes(JSONObject d, JSONObject times) {
    for (String slot : Meals.SLOTS) {
      JSONObject t = times.optJSONObject(slot);
      if (t == null) throw new IllegalArgumentException("Missing meal time.");
      if (t.optBoolean("enabled") && t.optInt("start", -1) < 0)
        throw new IllegalArgumentException(
            "Choose a time for " + slot.toLowerCase(Locale.ROOT) + " first.");
      if (t.optBoolean("enabled"))
        Engine.validateTask(
            Engine.task(slot, t.optInt("start", -1), t.optInt("duration", 30), false));
    }
    Engine.put(d, "mealTimes", Engine.copy(times));
    changed(d);
  }

  static void validate(JSONObject d) {
    if (d.optInt("scheduleVersion") < 1) return;
    for (String name : Engine.keys(Engine.object(d, "routines")))
      validateTasks(Engine.object(d, "routines").optJSONArray(name));
    JSONObject times = Engine.copy(mealTimes(d));
    for (String slot : Meals.SLOTS) {
      JSONObject t = times.optJSONObject(slot);
      if (t.optBoolean("enabled"))
        Engine.validateTask(
            Engine.task(slot, t.optInt("start", -1), t.optInt("duration", 30), false));
    }
    JSONObject week = Engine.object(d, "weekSchedules");
    for (String k : Engine.keys(week))
      if (!Arrays.asList("1", "2", "3", "4", "5", "6", "7").contains(k)
          || !Engine.object(d, "routines").has(week.optString(k)))
        throw new IllegalArgumentException("Invalid weekly schedule.");
  }
}
