package com.joel.forge;

import android.app.*;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.json.*;

/** Editors keep a private draft until Save; closing a sheet discards it. */
final class ScheduleUi {
  static void schedules(MainActivity a) {
    Ui.sheet(
        a,
        "Schedules",
        p -> {
          p.addView(
              Ui.text(a, "Build your routines here. Edit a single day from Plan.", 14, Ui.MUTED));
          JSONObject d = Store.read(a);
          List<String> names = Engine.keys(Engine.object(d, "routines"));
          Collections.sort(names);
          for (String name : names) {
            LinearLayout card = Ui.panel(a);
            card.addView(Ui.bold(a, name, 19, Ui.TEXT));
            card.addView(
                Ui.text(
                    a,
                    daysLabel(d, name)
                        + " · "
                        + Schedules.templateTasks(d, name).length()
                        + " activities",
                    12,
                    Ui.MUTED));
            card.setMinimumHeight(Ui.dp(a, 72));
            card.setOnClickListener(v -> template(a, name, false));
            card.setTag("schedule_" + name);
            Ui.addPanel(p, card);
          }
          TextView create = Ui.button(a, "+ Create schedule", true, () -> template(a, null, false));
          create.setTag("create_schedule");
          p.addView(create);
          p.addView(Ui.action(a, "Meal times", () -> mealTimes(a)));
          p.addView(Ui.action(a, "Existing repeating activities", () -> recurring(a)));
        });
  }

  static int mask(JSONObject d, String name) {
    int result = 0;
    JSONObject week = Engine.object(d, "weekSchedules");
    for (int i = 1; i <= 7; i++) if (name.equals(week.optString("" + i))) result |= 1 << (i - 1);
    return result;
  }

  static String daysLabel(JSONObject d, String name) {
    int mask = mask(d, name);
    if (mask == 0) return "Use manually";
    if (mask == 31) return "Monday–Friday";
    if (mask == 96) return "Saturday–Sunday";
    if (mask == 127) return "Every day";
    List<String> days = new ArrayList<>();
    for (int i = 0; i < 7; i++)
      if ((mask & (1 << i)) != 0)
        days.add(new String[] {"Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"}[i]);
    return String.join(", ", days);
  }

  static void template(MainActivity a, String original, boolean duplicate) {
    JSONObject d = Store.read(a);
    JSONObject metadata =
        original == null
            ? Engine.obj("useMealDefaults", true)
            : Engine.copy(Schedules.meta(d, original));
    JSONArray tasks = Schedules.templateTasks(d, original == null ? "" : original);
    String oldName = duplicate ? null : original;
    final Dialog[] dialog = new Dialog[1];
    dialog[0] =
        Ui.sheet(
            a,
            duplicate ? "Duplicate schedule" : original == null ? "New schedule" : "Edit schedule",
            p -> {
              EditText name =
                  Ui.input(
                      a,
                      "For example: Office day",
                      original == null ? "" : original + (duplicate ? " copy" : ""));
              name.setTag("schedule_name");
              Ui.field(p, "SCHEDULE NAME", name);
              final int[] selected = {original == null || duplicate ? 0 : mask(d, original)};
              Ui.label(p, "USE ON · LEAVE EMPTY FOR MANUAL USE");
              LinearLayout days = Ui.col(a);
              for (int i = 0; i < 7; i++) {
                final int bit = 1 << i;
                CheckBox cb = new CheckBox(a);
                cb.setText(
                    DayOfWeek.of(i + 1)
                        .getDisplayName(java.time.format.TextStyle.FULL, Locale.ENGLISH));
                cb.setTextColor(Ui.TEXT);
                cb.setMinHeight(Ui.dp(a, 48));
                cb.setChecked((selected[0] & bit) != 0);
                cb.setTag("assign_day_" + (i + 1));
                cb.setOnClickListener(
                    v -> {
                      if (cb.isChecked()) selected[0] |= bit;
                      else selected[0] &= ~bit;
                    });
                days.addView(cb);
              }
              p.addView(days);
              Ui.toggle(
                  p,
                  "Use default meal times",
                  metadata.optBoolean("useMealDefaults", true),
                  v -> {
                    Engine.put(metadata, "useMealDefaults", v);
                    if (!v)
                      for (int i = 0; i < tasks.length(); i++)
                        tasks.optJSONObject(i).remove("defaultMeal");
                  });
              p.addView(
                  Ui.text(
                      a,
                      "Meals appear from Settings → Meal times. Changing a meal here makes its time"
                          + " custom for this schedule.",
                      12,
                      Ui.MUTED));
              LinearLayout list = Ui.col(a);
              p.addView(list);
              Runnable render = () -> rows(a, list, tasks, metadata, null);
              render.run();
              p.addView(
                  Ui.button(
                      a,
                      "+ Add activity",
                      false,
                      () -> activity(a, tasks, null, metadata, render)));
              TextView save =
                  Ui.button(
                      a,
                      "Save schedule",
                      true,
                      () -> {
                        try {
                          Schedules.validateTasks(tasks);
                          String newName = name.getText().toString().trim();
                          JSONArray stored = new JSONArray();
                          for (int i = 0; i < tasks.length(); i++)
                            if (!tasks.optJSONObject(i).optBoolean("defaultMeal"))
                              stored.put(Engine.copy(tasks.optJSONObject(i)));
                          Runnable apply =
                              () ->
                                  attempt(
                                      a,
                                      () -> {
                                        Store.edit(
                                            a,
                                            x ->
                                                Schedules.saveTemplate(
                                                    x,
                                                    oldName,
                                                    newName,
                                                    stored,
                                                    metadata,
                                                    selected[0]));
                                        Ui.closeDialogs(a);
                                        a.refreshPlanner();
                                        schedules(a);
                                      });
                          String warning = Schedules.overlaps(tasks);
                          List<String> replaced = new ArrayList<>();
                          JSONObject week = Engine.object(Store.read(a), "weekSchedules");
                          for (int i = 1; i <= 7; i++)
                            if ((selected[0] & (1 << (i - 1))) != 0) {
                              String prev = week.optString("" + i);
                              if (!prev.isEmpty()
                                  && !prev.equals(oldName)
                                  && !prev.equals(newName)
                                  && !replaced.contains(prev)) replaced.add(prev);
                            }
                          if (!replaced.isEmpty())
                            warning =
                                "These days currently use "
                                    + String.join(", ", replaced)
                                    + ". Replace that weekly assignment? "
                                    + warning;
                          if (warning.isEmpty()) apply.run();
                          else Ui.confirm(a, "Check schedule", warning, apply);
                        } catch (Exception e) {
                          Ui.toast(a, e.getMessage());
                        }
                      });
              save.setTag("save_schedule");
              p.addView(save);
              p.addView(Ui.action(a, "Cancel", () -> dialog[0].dismiss()));
              if (original != null && !duplicate) {
                p.addView(Ui.action(a, "Duplicate schedule", () -> template(a, original, true)));
                p.addView(
                    Ui.action(
                        a,
                        "Delete schedule",
                        () ->
                            Ui.confirm(
                                a,
                                "Delete " + original + "?",
                                "Its weekly assignment will be removed. Completed work, day"
                                    + " overrides, to-dos and meal plans stay saved.",
                                () ->
                                    attempt(
                                        a,
                                        () -> {
                                          Store.edit(a, x -> Schedules.deleteTemplate(x, original));
                                          Ui.closeDialogs(a);
                                          a.refreshPlanner();
                                          schedules(a);
                                        }))));
              }
            });
  }

  static void editDay(MainActivity a, LocalDate date, boolean add) {
    JSONObject d = Store.read(a);
    JSONArray tasks = Schedules.copy(Engine.array(Engine.day(d, date), "tasks"));
    String expected = tasks.toString();
    final Dialog[] dialog = new Dialog[1];
    final Runnable[] render = new Runnable[1];
    dialog[0] =
        Ui.sheet(
            a,
            "Edit day · " + date.format(DateTimeFormatter.ofPattern("EEE, d MMM")),
            p -> {
              p.addView(
                  Ui.text(
                      a,
                      "Changes apply to this date only. Regular schedules are managed in Settings.",
                      14,
                      Ui.MUTED));
              LinearLayout list = Ui.col(a);
              p.addView(list);
              render[0] = () -> rows(a, list, tasks, null, date);
              render[0].run();
              p.addView(
                  Ui.button(
                      a, "+ Add activity", false, () -> activity(a, tasks, null, null, render[0])));
              TextView save =
                  Ui.button(
                      a,
                      "Save changes",
                      true,
                      () ->
                          attempt(
                              a,
                              () -> {
                                Schedules.validateTasks(tasks);
                                Runnable apply =
                                    () ->
                                        attempt(
                                            a,
                                            () -> {
                                              Store.edit(
                                                  a,
                                                  x -> Schedules.saveDay(x, date, tasks, expected));
                                              Ui.closeDialogs(a);
                                              a.refreshPlanner();
                                            });
                                String warning = Schedules.overlaps(tasks);
                                if (warning.isEmpty()) apply.run();
                                else Ui.confirm(a, "Check your day", warning, apply);
                              }));
              save.setTag("save_day_plan");
              p.addView(save);
              p.addView(Ui.action(a, "Cancel", () -> dialog[0].dismiss()));
            });
    if (add) activity(a, tasks, null, null, render[0]);
  }

  static void rows(
      MainActivity a, LinearLayout list, JSONArray tasks, JSONObject metadata, LocalDate date) {
    list.removeAllViews();
    JSONObject d = Store.read(a);
    List<JSONObject> sorted = new ArrayList<>();
    for (int i = 0; i < tasks.length(); i++) sorted.add(tasks.optJSONObject(i));
    sorted.sort(Comparator.comparingInt(t -> t.optInt("start")));
    if (sorted.isEmpty())
      list.addView(Ui.text(a, "No activities yet. Add the things you want to do.", 14, Ui.MUTED));
    for (JSONObject task : sorted) {
      LinearLayout card = Ui.panel(a);
      card.addView(Ui.bold(a, task.optString("title"), 17, Ui.TEXT));
      card.addView(
          Ui.text(
              a,
              Engine.time(task.optInt("start"))
                  + "–"
                  + Engine.time(task.optInt("start") + task.optInt("duration")),
              13,
              Ui.MUTED));
      String slot = Schedules.slot(task);
      if (!slot.isEmpty() && metadata != null)
        card.addView(
            Ui.text(
                a,
                task.optBoolean("defaultMeal") ? "Default meal time" : "Custom meal time",
                11,
                Ui.MINT));
      if (date != null && Schedules.protectedTask(d, task))
        card.addView(Ui.text(a, "Started or recorded · kept in history", 12, Ui.MUTED));
      else {
        Ui.buttons(
            card,
            Ui.action(
                a,
                "Edit",
                () ->
                    activity(a, tasks, task, metadata, () -> rows(a, list, tasks, metadata, date))),
            Ui.action(
                a,
                "Delete",
                () -> {
                  int index = -1;
                  for (int i = 0; i < tasks.length(); i++)
                    if (tasks.optJSONObject(i).optString("id").equals(task.optString("id"))) {
                      index = i;
                      break;
                    }
                  if (index < 0) return;
                  tasks.remove(index);
                  if (metadata != null && !slot.isEmpty())
                    Engine.array(metadata, "disabledMeals").put(slot);
                  rows(a, list, tasks, metadata, date);
                  LinearLayout undo = Ui.row(a);
                  Ui.grow(undo, Ui.text(a, "Activity deleted", 13, Ui.MUTED));
                  TextView button =
                      Ui.action(
                          a,
                          "Undo",
                          () -> {
                            tasks.put(task);
                            if (metadata != null) {
                              JSONArray disabled = Engine.array(metadata, "disabledMeals");
                              for (int i = disabled.length() - 1; i >= 0; i--)
                                if (slot.equals(disabled.optString(i))) disabled.remove(i);
                            }
                            rows(a, list, tasks, metadata, date);
                          });
                  button.setTag("undo_activity_delete");
                  undo.addView(button);
                  list.addView(undo);
                }));
      }
      Ui.addPanel(list, card);
    }
  }

  static void activity(
      MainActivity a, JSONArray tasks, JSONObject existing, JSONObject metadata, Runnable refresh) {
    JSONObject initial =
        existing == null
            ? Engine.task("", Math.min(1380, Engine.minute(LocalTime.now()) + 5), 30, false)
            : Engine.copy(existing);
    final Dialog[] dialog = new Dialog[1];
    dialog[0] =
        Ui.sheet(
            a,
            existing == null ? "New activity" : "Edit activity",
            p -> {
              EditText title = Ui.input(a, "Activity name", initial.optString("title"));
              title.setTag("activity_title");
              Ui.field(p, "ACTIVITY", title);
              String[] kinds = {"Activity", "Breakfast", "Lunch", "Dinner"};
              int selected = 0;
              for (int i = 1; i < kinds.length; i++)
                if (kinds[i].equals(Schedules.slot(initial))) selected = i;
              Spinner kind = Ui.select(p, "TYPE", kinds, selected);
              kind.setTag("activity_kind");
              int[] times = {
                initial.optInt("start"), initial.optInt("start") + initial.optInt("duration")
              };
              TextView start = Ui.button(a, Engine.time(times[0]), false, () -> {});
              TextView end = Ui.button(a, Engine.time(times[1]), false, () -> {});
              start.setTag("activity_start");
              end.setTag("activity_end");
              start.setOnClickListener(
                  v ->
                      a.pickTime(
                          times[0],
                          m -> {
                            times[0] = m;
                            start.setText(Engine.time(m));
                          }));
              end.setOnClickListener(
                  v ->
                      a.pickTime(
                          Math.min(1439, times[1]),
                          m -> {
                            times[1] = m;
                            end.setText(Engine.time(m));
                          }));
              Ui.field(p, "START TIME", start);
              Ui.field(p, "END TIME", end);
              boolean[] reminder = {initial.optBoolean("reminder", true)},
                  essential = {initial.optBoolean("essential")};
              Ui.toggle(p, "Reminder at start", reminder[0], v -> reminder[0] = v);
              Ui.toggle(p, "Daily essential", essential[0], v -> essential[0] = v);
              TextView save =
                  Ui.button(
                      a,
                      "Apply activity",
                      true,
                      () ->
                          attempt(
                              a,
                              () -> {
                                JSONObject value = Engine.copy(initial);
                                String slot =
                                    kind.getSelectedItemPosition() == 0
                                        ? ""
                                        : kinds[kind.getSelectedItemPosition()];
                                String name = title.getText().toString().trim();
                                if (name.isEmpty() && !slot.isEmpty()) name = slot;
                                Engine.put(value, "title", name);
                                Engine.put(value, "start", times[0]);
                                Engine.put(value, "duration", times[1] - times[0]);
                                Engine.put(value, "reminder", reminder[0]);
                                Engine.put(value, "essential", essential[0]);
                                Engine.put(value, "mealSlot", slot);
                                value.remove("defaultMeal");
                                JSONArray candidate = Schedules.copy(tasks);
                                replace(candidate, value);
                                Schedules.validateTasks(candidate);
                                replace(tasks, value);
                                if (metadata != null && !slot.isEmpty()) {
                                  JSONArray disabled = Engine.array(metadata, "disabledMeals");
                                  for (int i = disabled.length() - 1; i >= 0; i--)
                                    if (slot.equals(disabled.optString(i))) disabled.remove(i);
                                }
                                dialog[0].dismiss();
                                refresh.run();
                              }));
              save.setTag("apply_activity");
              p.addView(save);
              p.addView(Ui.action(a, "Cancel", () -> dialog[0].dismiss()));
            });
  }

  static void replace(JSONArray tasks, JSONObject value) {
    for (int i = 0; i < tasks.length(); i++)
      if (value.optString("id").equals(tasks.optJSONObject(i).optString("id"))) {
        try {
          tasks.put(i, value);
        } catch (JSONException e) {
          throw new IllegalArgumentException(e);
        }
        return;
      }
    tasks.put(value);
  }

  static void mealTimes(MainActivity a) {
    JSONObject times = Engine.copy(Schedules.mealTimes(Store.read(a)));
    final Dialog[] dialog = new Dialog[1];
    dialog[0] =
        Ui.sheet(
            a,
            "Meal times",
            p -> {
              p.addView(
                  Ui.text(
                      a,
                      "Choose each meal time. New schedules preload enabled meals. Custom meal"
                          + " times and edited days stay as you set them.",
                      14,
                      Ui.MUTED));
              for (String slot : Meals.SLOTS) {
                JSONObject t = times.optJSONObject(slot);
                LinearLayout card = Ui.panel(a);
                card.addView(Ui.bold(a, slot, 19, Ui.TEXT));
                Ui.toggle(
                    card,
                    "Include " + slot.toLowerCase(Locale.ROOT),
                    t.optBoolean("enabled"),
                    v -> Engine.put(t, "enabled", v));
                TextView time =
                    Ui.button(
                        a,
                        t.optInt("start", -1) < 0 ? "Choose time" : Engine.time(t.optInt("start")),
                        false,
                        () -> {});
                time.setTag("meal_time_" + slot);
                time.setOnClickListener(
                    v ->
                        a.pickTime(
                            t.optInt("start", -1) < 0
                                ? Engine.minute(LocalTime.now())
                                : t.optInt("start"),
                            m -> {
                              Engine.put(t, "start", m);
                              time.setText(Engine.time(m));
                            }));
                card.addView(time);
                EditText duration =
                    Ui.input(a, "Minutes", String.valueOf(t.optInt("duration", 30)));
                duration.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
                duration.setTag("meal_duration_" + slot);
                Ui.field(card, "TIME TO EAT · MINUTES", duration);
                duration.addTextChangedListener(
                    new android.text.TextWatcher() {
                      public void beforeTextChanged(
                          CharSequence s, int start, int count, int after) {}

                      public void onTextChanged(CharSequence s, int start, int before, int count) {
                        try {
                          Engine.put(t, "duration", Integer.parseInt(s.toString()));
                        } catch (NumberFormatException e) {
                          Engine.put(t, "duration", 0);
                        }
                      }

                      public void afterTextChanged(android.text.Editable s) {}
                    });
                Ui.toggle(
                    card,
                    "Reminder",
                    t.optBoolean("reminder", true),
                    v -> Engine.put(t, "reminder", v));
                Ui.addPanel(p, card);
              }
              TextView save =
                  Ui.button(
                      a,
                      "Save meal times",
                      true,
                      () ->
                          attempt(
                              a,
                              () -> {
                                Store.edit(a, d -> Schedules.saveMealTimes(d, times));
                                dialog[0].dismiss();
                                a.refreshPlanner();
                                Ui.toast(a, "Meal times saved");
                              }));
              save.setTag("save_meal_times");
              p.addView(save);
              p.addView(Ui.action(a, "Cancel", () -> dialog[0].dismiss()));
            });
  }

  static void choose(MainActivity a, LocalDate date) {
    List<String> names = Engine.keys(Engine.object(Store.read(a), "routines"));
    Collections.sort(names);
    if (names.isEmpty()) {
      Ui.toast(a, "Create a schedule in Settings first.");
      return;
    }
    new AlertDialog.Builder(a)
        .setTitle("Choose schedule · " + date)
        .setItems(
            names.toArray(new String[0]),
            (dialog, index) ->
                Ui.confirm(
                    a,
                    "Use " + names.get(index) + " today?",
                    "This date only. Pending routine activities are replaced; recorded work and"
                        + " linked to-dos stay saved. Weekly assignments stay unchanged.",
                    () ->
                        attempt(
                            a,
                            () -> {
                              Store.edit(a, d -> Schedules.useForDay(d, date, names.get(index)));
                              a.refreshPlanner();
                            })))
        .show();
  }

  static void reminderSettings(MainActivity a) {
    JSONObject d = Store.read(a);
    final Dialog[] dialog = new Dialog[1];
    dialog[0] =
        Ui.sheet(
            a,
            "Activity reminders",
            p -> {
              int[] values = {0, 5, 10, 15, 30};
              int selected = 0;
              for (int i = 0; i < values.length; i++)
                if (values[i] == d.optInt("advanceReminderMinutes", 5)) selected = i;
              Spinner advance =
                  Ui.select(
                      p,
                      "REMIND ME",
                      new String[] {
                        "At start time",
                        "5 minutes before",
                        "10 minutes before",
                        "15 minutes before",
                        "30 minutes before"
                      },
                      selected);
              boolean[] visible = {d.optBoolean("lockscreenReminders", true)};
              Ui.toggle(p, "Show reminder details on lock screen", visible[0], v -> visible[0] = v);
              p.addView(
                  Ui.text(
                      a,
                      "Lock-screen reminders show the activity title and quick actions. Start and"
                          + " Skip can work without opening FORGE; your phone may require an"
                          + " unlock. Changing the time requires unlocking. Enable lock-screen"
                          + " notifications in phone settings.",
                      13,
                      Ui.MUTED));
              p.addView(
                  Ui.button(
                      a,
                      "Save reminder settings",
                      true,
                      () -> {
                        Store.edit(
                            a,
                            x -> {
                              Engine.put(
                                  x,
                                  "advanceReminderMinutes",
                                  values[advance.getSelectedItemPosition()]);
                              Engine.put(x, "lockscreenReminders", visible[0]);
                            });
                        dialog[0].dismiss();
                        a.refreshPlanner();
                        PlannerUi.reminderPermission(a);
                      }));
              p.addView(
                  Ui.action(
                      a,
                      "Phone notification settings",
                      () ->
                          a.startActivity(
                              new android.content.Intent(
                                      android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                  .putExtra(
                                      android.provider.Settings.EXTRA_APP_PACKAGE,
                                      a.getPackageName()))));
            });
  }

  static void changeTime(
      MainActivity a, String date, String id, int expectedStart, int notification) {
    JSONObject t = ActivityActions.target(Store.read(a), date, id, expectedStart);
    if (t == null || Schedules.protectedTask(Store.read(a), t)) {
      Ui.toast(a, "This activity changed or has already started. Review it in Plan.");
      return;
    }
    a.pickTime(
        expectedStart,
        minute ->
            attempt(
                a,
                () -> {
                  JSONObject candidate = Engine.copy(t);
                  Engine.put(candidate, "start", minute);
                  Engine.validateTask(candidate);
                  Runnable apply =
                      () ->
                          attempt(
                              a,
                              () -> {
                                Store.edit(
                                    a,
                                    d ->
                                        ActivityActions.reschedule(
                                            d,
                                            date,
                                            id,
                                            expectedStart,
                                            minute,
                                            System.currentTimeMillis()));
                                a.getSystemService(NotificationManager.class).cancel(notification);
                                a.refreshPlanner();
                                Ui.toast(a, "Time changed for this day only");
                              });
                  String warning =
                      Planner.activityWarning(Store.read(a), LocalDate.parse(date), candidate);
                  if (warning.isEmpty()) apply.run();
                  else Ui.confirm(a, "Check your day", warning, apply);
                }));
  }

  static void recurring(MainActivity a) {
    Ui.sheet(
        a,
        "Repeating activities",
        p -> {
          p.addView(
              Ui.text(
                  a,
                  "Older individually repeating activities remain active. New weekly routines are"
                      + " managed in Schedules.",
                  13,
                  Ui.MUTED));
          JSONArray list = Engine.array(Store.read(a), "recurring");
          if (list.length() == 0)
            p.addView(Ui.text(a, "No older repeating activities.", 14, Ui.MUTED));
          for (int i = 0; i < list.length(); i++) {
            JSONObject t = list.optJSONObject(i);
            p.addView(
                Ui.bold(
                    a, t.optString("title") + " · " + Engine.time(t.optInt("start")), 16, Ui.TEXT));
            p.addView(
                Ui.action(
                    a,
                    "Stop repeating",
                    () ->
                        Ui.confirm(
                            a,
                            "Stop repeating this activity?",
                            "Existing day plans stay saved. Future new days will no longer add it.",
                            () -> {
                              Store.edit(
                                  a,
                                  d -> {
                                    JSONArray r = Engine.array(d, "recurring");
                                    for (int j = r.length() - 1; j >= 0; j--)
                                      if (r.optJSONObject(j)
                                          .optString("recurringId")
                                          .equals(t.optString("recurringId"))) r.remove(j);
                                  });
                              Ui.closeDialogs(a);
                              a.refreshPlanner();
                              schedules(a);
                            })));
          }
        });
  }

  static void attempt(MainActivity a, Runnable action) {
    try {
      action.run();
    } catch (Exception e) {
      Ui.toast(a, e.getMessage() == null ? "Could not save this change." : e.getMessage());
    }
  }
}
