package com.joel.forge;

import android.app.*;
import android.content.*;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.*;
import org.json.*;

/** Small native sheets keep Today / Plan / Life focused. */
final class PlannerUi {
  static void change(MainActivity a, Consumer<JSONObject> action) {
    Store.edit(a, action);
    a.refreshPlanner();
  }

  static void today(MainActivity a, LinearLayout body) {
    JSONObject d = Store.read(a);
    String date = Engine.date();
    LinearLayout heading = Ui.row(a);
    Ui.grow(heading, Ui.bold(a, "To-dos today", 20, Ui.TEXT));
    TextView add = Ui.action(a, "+ Add", () -> quickAdd(a, date, ""));
    add.setTag("add_todo");
    heading.addView(add);
    body.addView(heading);
    List<JSONObject> all = Planner.todos(d, date, null, true);
    int done = 0;
    for (JSONObject t : all) if (t.optBoolean("done")) done++;
    body.addView(Ui.text(a, done + " / " + all.size() + " done", 12, Ui.MUTED));
    int count = 0;
    for (JSONObject t : all) if (!t.optBoolean("done") && count++ < 3) row(a, body, t, () -> {});
    if (all.isEmpty())
      body.addView(Ui.text(a, "Add something to remember, with or without a time.", 14, Ui.MUTED));
    Ui.buttons(
        body,
        Ui.action(a, "All to-dos", () -> list(a, date, null)),
        Ui.action(a, "What next?", () -> whatNext(a)));
    Ui.buttons(
        body,
        Ui.action(a, "Quick inbox", () -> list(a, "", null)),
        Ui.action(a, "Close the day", a::review));
    int stale = Planner.staleCount(d, LocalDate.now());
    if (stale > 0 && !date.equals(d.optString("restartAt")))
      body.addView(Ui.action(a, stale + " older to-dos · Review or restart", () -> restart(a)));
  }

  static void row(MainActivity a, LinearLayout parent, JSONObject t, Runnable after) {
    LinearLayout row = Ui.row(a);
    CheckBox check = new CheckBox(a);
    check.setChecked(t.optBoolean("done"));
    check.setButtonTintList(
        android.content.res.ColorStateList.valueOf(t.optBoolean("done") ? Ui.MINT : Ui.MUTED));
    check.setContentDescription(
        (t.optBoolean("done") ? "Reopen " : "Complete ") + t.optString("title"));
    row.addView(check, new LinearLayout.LayoutParams(Ui.dp(a, 48), Ui.dp(a, 58)));
    check.setOnClickListener(
        v -> {
          change(
              a,
              d ->
                  Planner.complete(
                      d, t.optString("id"), check.isChecked(), System.currentTimeMillis()));
          after.run();
        });
    LinearLayout info = Ui.col(a);
    info.addView(Ui.text(a, t.optString("title"), 15, Ui.TEXT));
    String sub = Planner.blockLabel(Store.read(a), t) + " · " + t.optString("category", "Personal");
    if (t.optInt("minutes") > 0) sub += " · " + t.optInt("minutes") + " min";
    if (!t.optString("date").isEmpty() && t.optString("date").equals(t.optString("topDate")))
      sub += " · Priority";
    info.addView(Ui.text(a, sub, 11, Ui.MUTED));
    info.setMinimumHeight(Ui.dp(a, 58));
    info.setGravity(Gravity.CENTER_VERTICAL);
    info.setOnClickListener(v -> details(a, t.optString("id")));
    Ui.grow(row, info);
    parent.addView(row);
  }

  static void list(MainActivity a, String date, String block) {
    JSONObject d = Store.read(a);
    String title =
        date.isEmpty()
            ? "Quick inbox"
            : LocalDate.parse(date).format(DateTimeFormatter.ofPattern("EEE, d MMM")) + " · To-dos";
    if (block != null && !block.isEmpty()) {
      JSONObject b = Engine.findTask(d, date, block);
      if (b != null) title = b.optString("title") + " · To-dos";
    }
    Ui.sheet(
        a,
        title,
        p -> {
          LinearLayout top = Ui.row(a);
          Ui.grow(
              top,
              Ui.button(
                  a, "+ Add to-do", true, () -> quickAdd(a, date, block == null ? "" : block)));
          top.addView(
              Ui.action(
                  a,
                  "Pick day",
                  () ->
                      pickDate(
                          a,
                          date.isEmpty() ? LocalDate.now() : LocalDate.parse(date),
                          v -> list(a, v.toString(), null))));
          p.addView(top);
          if (date.isEmpty())
            p.addView(Ui.text(a, "Capture now. Choose a date when you’re ready.", 13, Ui.MUTED));
          List<String> cats = new ArrayList<>();
          cats.add("All");
          for (JSONObject t : Planner.todos(Store.read(a), date, block, true))
            if (!cats.contains(t.optString("category", "Personal")))
              cats.add(t.optString("category", "Personal"));
          Spinner filter = Ui.select(p, "CATEGORY", cats.toArray(new String[0]), 0);
          LinearLayout items = Ui.col(a);
          p.addView(items);
          final boolean[] completed = {false};
          Runnable render = () -> listRefresh(a, items, date, block, filter, cats, completed);
          filter.setOnItemSelectedListener(
              new AdapterView.OnItemSelectedListener() {
                public void onItemSelected(AdapterView<?> v, View x, int pos, long id) {
                  render.run();
                }

                public void onNothingSelected(AdapterView<?> v) {}
              });
          render.run();
          if (!date.isEmpty())
            p.addView(
                Ui.action(
                    a,
                    "Tomorrow’s priorities",
                    () -> priorities(a, LocalDate.now().plusDays(1).toString())));
        });
  }

  private static void listRefresh(
      MainActivity a,
      LinearLayout items,
      String date,
      String block,
      Spinner filter,
      List<String> cats,
      boolean[] completed) {
    items.removeAllViews();
    int done = 0;
    for (JSONObject t : Planner.todos(Store.read(a), date, block, true)) {
      if (filter.getSelectedItemPosition() > 0
          && !cats.get(filter.getSelectedItemPosition())
              .equals(t.optString("category", "Personal"))) continue;
      if (t.optBoolean("done")) {
        done++;
        if (!completed[0]) continue;
      }
      row(a, items, t, () -> listRefresh(a, items, date, block, filter, cats, completed));
    }
    if (done > 0)
      items.addView(
          Ui.action(
              a,
              (completed[0] ? "Hide" : "Show") + " completed · " + done,
              () -> {
                completed[0] = !completed[0];
                listRefresh(a, items, date, block, filter, cats, completed);
              }));
  }

  static void quickAdd(MainActivity a, String date, String block) {
    final Dialog[] dialog = new Dialog[1];
    dialog[0] =
        Ui.sheet(
            a,
            date.isEmpty() ? "Quick capture" : "Add a to-do",
            p -> {
              EditText title = Ui.input(a, "What needs doing?", "");
              title.setTag("quick_todo_title");
              p.addView(title);
              p.addView(
                  Ui.text(
                      a,
                      date.isEmpty()
                          ? "Saved to Inbox without a date."
                          : "For "
                              + date
                              + " · "
                              + (block.isEmpty() ? "Anytime" : "Linked activity"),
                      13,
                      Ui.MUTED));
              TextView save =
                  Ui.button(
                      a,
                      "Add to-do",
                      true,
                      () -> {
                        try {
                          JSONObject t = Planner.todo(title.getText().toString().trim(), date);
                          Engine.put(t, "blockId", block);
                          Planner.validateTodo(t);
                          Ui.closeDialogs(a);
                          change(a, d -> Planner.save(d, t));
                          if (!block.isEmpty()) reminderPermission(a);
                          Ui.toast(a, "To-do added");
                        } catch (IllegalArgumentException e) {
                          Ui.toast(a, e.getMessage());
                        }
                      });
              save.setTag("quick_todo_save");
              p.addView(save);
              p.addView(
                  Ui.action(
                      a,
                      "Details & reminder",
                      () -> {
                        JSONObject t = Planner.todo(title.getText().toString(), date);
                        Engine.put(t, "blockId", block);
                        dialog[0].dismiss();
                        editor(a, t, date, block);
                      }));
            });
  }

  static void editor(MainActivity a, JSONObject existing, String initialDate, String initialBlock) {
    JSONObject initial = existing == null ? Planner.todo("", initialDate) : Engine.copy(existing);
    if (existing == null) Engine.put(initial, "blockId", initialBlock);
    final String[] date = {initial.optString("date")}, block = {initial.optString("blockId")};
    final long[] reminder = {initial.optLong("remindAt")}, deadline = {initial.optLong("deadline")};
    final Dialog[] dialog = new Dialog[1];
    dialog[0] =
        Ui.sheet(
            a,
            existing == null ? "New to-do" : "Edit to-do",
            p -> {
              EditText title = Ui.input(a, "What needs doing?", initial.optString("title"));
              title.setTag("todo_title");
              Ui.field(p, "TO-DO", title);
              TextView dateButton =
                  Ui.button(a, date[0].isEmpty() ? "Inbox · no date" : date[0], false, () -> {});
              TextView blockButton =
                  Ui.button(a, Planner.blockLabel(Store.read(a), initial), false, () -> {});
              dateButton.setOnClickListener(
                  v ->
                      pickDate(
                          a,
                          date[0].isEmpty() ? LocalDate.now() : LocalDate.parse(date[0]),
                          chosen -> {
                            date[0] = chosen.toString();
                            block[0] = "";
                            dateButton.setText(date[0]);
                            blockButton.setText("Anytime");
                          }));
              Ui.field(p, "WHEN", dateButton);
              p.addView(
                  Ui.action(
                      a,
                      "Keep in Inbox without a date",
                      () -> {
                        date[0] = "";
                        block[0] = "";
                        dateButton.setText("Inbox · no date");
                        blockButton.setText("Anytime");
                      }));
              blockButton.setOnClickListener(
                  v -> {
                    if (date[0].isEmpty()) {
                      Ui.toast(a, "Choose a date first.");
                      return;
                    }
                    List<JSONObject> blocks = Engine.tasks(Store.read(a), LocalDate.parse(date[0]));
                    String[] names = new String[blocks.size() + 1];
                    names[0] = "Anytime";
                    for (int i = 0; i < blocks.size(); i++)
                      names[i + 1] =
                          blocks.get(i).optString("title")
                              + " · "
                              + Engine.time(blocks.get(i).optInt("start"));
                    new AlertDialog.Builder(a)
                        .setTitle("Link to an activity")
                        .setItems(
                            names,
                            (di, i) -> {
                              block[0] = i == 0 ? "" : blocks.get(i - 1).optString("id");
                              blockButton.setText(names[i]);
                            })
                        .show();
                  });
              Ui.field(p, "ACTIVITY · OPTIONAL", blockButton);
              EditText category =
                  Ui.input(
                      a, "Work, Personal, College…", initial.optString("category", "Personal"));
              Ui.field(p, "CATEGORY", category);
              EditText estimate =
                  Ui.input(
                      a,
                      "Leave blank if unknown",
                      initial.optInt("minutes") == 0
                          ? ""
                          : String.valueOf(initial.optInt("minutes")));
              estimate.setInputType(InputType.TYPE_CLASS_NUMBER);
              Ui.field(p, "ESTIMATED MINUTES · OPTIONAL", estimate);
              TextView remind =
                  Ui.button(a, labelTime("Set a reminder", reminder[0]), false, () -> {});
              remind.setOnClickListener(
                  v ->
                      pickDateTime(
                          a,
                          date[0],
                          time -> {
                            reminder[0] = time;
                            remind.setText(labelTime("Set a reminder", time));
                          }));
              Ui.field(p, "REMINDER · OPTIONAL", remind);
              p.addView(
                  Ui.action(
                      a,
                      "Clear reminder",
                      () -> {
                        reminder[0] = 0;
                        remind.setText("Set a reminder");
                      }));
              TextView due =
                  Ui.button(a, labelTime("Set a deadline", deadline[0]), false, () -> {});
              due.setOnClickListener(
                  v ->
                      pickDateTime(
                          a,
                          date[0],
                          time -> {
                            deadline[0] = time;
                            due.setText(labelTime("Set a deadline", time));
                          }));
              Ui.field(p, "DEADLINE · OPTIONAL", due);
              p.addView(
                  Ui.action(
                      a,
                      "Clear deadline",
                      () -> {
                        deadline[0] = 0;
                        due.setText("Set a deadline");
                      }));
              p.addView(
                  Ui.text(
                      a,
                      "Linked to-dos appear when the activity starts. A deadline only sends a"
                          + " notification when you also set a reminder.",
                      12,
                      Ui.MUTED));
              TextView save =
                  Ui.button(
                      a,
                      "Save to-do",
                      true,
                      () -> {
                        try {
                          JSONObject t = Engine.copy(initial);
                          Engine.put(t, "title", title.getText().toString().trim());
                          Engine.put(t, "date", date[0]);
                          Engine.put(t, "blockId", block[0]);
                          String cat = category.getText().toString().trim();
                          Engine.put(t, "category", cat.isEmpty() ? "Personal" : cat);
                          String mins = estimate.getText().toString().trim();
                          Engine.put(t, "minutes", mins.isEmpty() ? 0 : Integer.parseInt(mins));
                          Engine.put(t, "remindAt", reminder[0]);
                          Engine.put(t, "deadline", deadline[0]);
                          Planner.validateTodo(t);
                          if (reminder[0] > 0 && reminder[0] <= System.currentTimeMillis()) {
                            Ui.toast(a, "Choose a future reminder or clear the old one.");
                            return;
                          }
                          Runnable apply =
                              () -> {
                                dialog[0].dismiss();
                                change(a, d -> Planner.save(d, t));
                                if (reminder[0] > 0 || !block[0].isEmpty()) reminderPermission(a);
                                Ui.toast(a, "To-do saved");
                              };
                          String warning = Planner.capacityWarning(Store.read(a), t);
                          if (warning.isEmpty()) apply.run();
                          else Ui.confirm(a, "A full activity", warning, apply);
                        } catch (Exception e) {
                          Ui.toast(
                              a,
                              e instanceof NumberFormatException
                                  ? "Enter a valid minute estimate."
                                  : e.getMessage());
                        }
                      });
              save.setTag("todo_save");
              p.addView(save);
            });
  }

  static String labelTime(String empty, long time) {
    return time == 0
        ? empty
        : Instant.ofEpochMilli(time)
            .atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("d MMM · h:mm a"));
  }

  static void pickDate(MainActivity a, LocalDate from, Consumer<LocalDate> save) {
    new DatePickerDialog(
            a,
            (v, y, m, d) -> save.accept(LocalDate.of(y, m + 1, d)),
            from.getYear(),
            from.getMonthValue() - 1,
            from.getDayOfMonth())
        .show();
  }

  static void pickDateTime(MainActivity a, String from, LongConsumer save) {
    pickDate(
        a,
        from.isEmpty() ? LocalDate.now() : LocalDate.parse(from),
        date ->
            a.pickTime(
                Math.min(1439, Engine.minute(LocalTime.now()) + 15),
                minute ->
                    save.accept(
                        date.atStartOfDay(ZoneId.systemDefault())
                            .plusMinutes(minute)
                            .toInstant()
                            .toEpochMilli())));
  }

  static void details(MainActivity a, String id) {
    JSONObject t = Planner.find(Store.read(a), id);
    if (t == null) return;
    final Dialog[] dialog = new Dialog[1];
    dialog[0] =
        Ui.sheet(
            a,
            t.optString("title"),
            p -> {
              p.addView(
                  Ui.text(
                      a,
                      (t.optString("date").isEmpty() ? "Inbox" : t.optString("date"))
                          + " · "
                          + Planner.blockLabel(Store.read(a), t),
                      14,
                      Ui.MUTED));
              if (t.optInt("minutes") > 0)
                p.addView(Ui.text(a, t.optInt("minutes") + " min estimated", 14, Ui.MUTED));
              if (t.optLong("deadline") > 0)
                p.addView(Ui.text(a, "Due " + labelTime("", t.optLong("deadline")), 14, Ui.MUTED));
              if (t.optLong("remindAt") > 0)
                p.addView(
                    Ui.text(a, "Reminder " + labelTime("", t.optLong("remindAt")), 14, Ui.MUTED));
              Ui.space(p, 16);
              p.addView(
                  Ui.button(
                      a,
                      t.optBoolean("done") ? "Reopen to-do" : "Mark done",
                      true,
                      () -> {
                        Ui.closeDialogs(a);
                        change(
                            a,
                            d ->
                                Planner.complete(
                                    d, id, !t.optBoolean("done"), System.currentTimeMillis()));
                      }));
              p.addView(
                  Ui.action(
                      a,
                      "Edit details",
                      () -> {
                        dialog[0].dismiss();
                        editor(a, t, t.optString("date"), t.optString("blockId"));
                      }));
              if (!t.optBoolean("done")) {
                p.addView(
                    Ui.action(
                        a,
                        "Move to tomorrow",
                        () -> {
                          Ui.closeDialogs(a);
                          change(
                              a,
                              d ->
                                  Planner.move(
                                      d,
                                      id,
                                      LocalDate.now().plusDays(1).toString(),
                                      System.currentTimeMillis()));
                        }));
                p.addView(
                    Ui.action(
                        a,
                        "Pick another day",
                        () ->
                            pickDate(
                                a,
                                LocalDate.now(),
                                date -> {
                                  Ui.closeDialogs(a);
                                  change(
                                      a,
                                      d ->
                                          Planner.move(
                                              d, id, date.toString(), System.currentTimeMillis()));
                                })));
                p.addView(
                    Ui.action(
                        a,
                        "Keep today",
                        () -> {
                          Ui.closeDialogs(a);
                          change(
                              a,
                              d -> {
                                Planner.move(d, id, Engine.date(), System.currentTimeMillis());
                              });
                        }));
                p.addView(
                    Ui.action(
                        a,
                        "Park in Inbox",
                        () -> {
                          Ui.closeDialogs(a);
                          change(a, d -> Planner.move(d, id, "", System.currentTimeMillis()));
                        }));
                if (!t.optString("date").isEmpty())
                  p.addView(
                      Ui.action(
                          a, "Choose day’s top three", () -> priorities(a, t.optString("date"))));
              }
              p.addView(
                  Ui.action(
                      a,
                      "Delete to-do",
                      () ->
                          Ui.confirm(
                              a,
                              "Delete this to-do?",
                              "Its saved completion history stays in FORGE.",
                              () -> {
                                Ui.closeDialogs(a);
                                change(
                                    a,
                                    d -> {
                                      JSONArray ar = Engine.array(d, "todos");
                                      for (int i = ar.length() - 1; i >= 0; i--)
                                        if (ar.optJSONObject(i).optString("id").equals(id))
                                          ar.remove(i);
                                      Engine.history(
                                          d,
                                          "Deleted to-do: " + t.optString("title"),
                                          System.currentTimeMillis());
                                    });
                              })));
            });
  }

  static void priorities(MainActivity a, String date) {
    Ui.sheet(
        a,
        "Top three · " + date,
        p -> {
          p.addView(
              Ui.text(a, "Choose up to three unfinished to-dos for this date.", 14, Ui.MUTED));
          for (JSONObject t : Planner.todos(Store.read(a), date, null, false)) {
            CheckBox c = new CheckBox(a);
            c.setText(t.optString("title"));
            c.setTextColor(Ui.TEXT);
            c.setMinHeight(Ui.dp(a, 52));
            c.setChecked(date.equals(t.optString("topDate")));
            c.setOnClickListener(
                v -> {
                  try {
                    change(a, d -> Planner.priority(d, t.optString("id"), c.isChecked()));
                  } catch (IllegalArgumentException e) {
                    c.setChecked(false);
                    Ui.toast(a, e.getMessage());
                  }
                });
            p.addView(c);
          }
          p.addView(Ui.action(a, "+ Add a to-do", () -> quickAdd(a, date, "")));
        });
  }

  static void whatNext(MainActivity a) {
    Ui.sheet(
        a,
        "What next?",
        p -> {
          int available = Planner.available(Store.read(a), LocalDateTime.now());
          p.addView(
              Ui.text(
                  a,
                  available == 0
                      ? "No free time in the current plan. You may be on an outing or in Sleep"
                          + " Mode."
                      : "Up to " + available + " min before your next boundary.",
                  14,
                  Ui.MUTED));
          EditText mins =
              Ui.input(
                  a, "Minutes available", String.valueOf(Math.min(30, Math.max(1, available))));
          mins.setInputType(InputType.TYPE_CLASS_NUMBER);
          Ui.field(p, "TIME YOU WANT TO USE", mins);
          LinearLayout result = Ui.col(a);
          Runnable suggest =
              () -> {
                result.removeAllViews();
                try {
                  int requested = Integer.parseInt(mins.getText().toString());
                  if (requested < 1 || requested > 1440) throw new NumberFormatException();
                  JSONObject t = Planner.next(Store.read(a), LocalDateTime.now(), requested);
                  if (t == null)
                    result.addView(
                        Ui.text(
                            a,
                            "No matching to-do. Add an estimate, choose a different time, or take a"
                                + " break.",
                            15,
                            Ui.MUTED));
                  else {
                    result.addView(Ui.bold(a, t.optString("title"), 22, Ui.TEXT));
                    result.addView(
                        Ui.text(
                            a,
                            t.optInt("minutes") == 0
                                ? "No estimate yet—check whether it fits."
                                : t.optInt("minutes") + " min estimated",
                            14,
                            Ui.MUTED));
                    result.addView(
                        Ui.button(a, "Open to-do", true, () -> details(a, t.optString("id"))));
                  }
                } catch (NumberFormatException e) {
                  Ui.toast(a, "Enter 1–1440 minutes.");
                }
              };
          p.addView(Ui.button(a, "Find something that fits", true, suggest));
          p.addView(result);
          suggest.run();
        });
  }

  static void closing(MainActivity a, Runnable journal) {
    Ui.sheet(
        a,
        "Close the day",
        p -> {
          List<JSONObject> all = Planner.todos(Store.read(a), Engine.date(), null, true);
          int done = 0;
          for (JSONObject t : all) if (t.optBoolean("done")) done++;
          p.addView(Ui.bold(a, done + " of " + all.size() + " to-dos finished", 21, Ui.TEXT));
          p.addView(
              Ui.text(
                  a,
                  "Keep, move or finish each remaining to-do. Nothing rolls forward automatically.",
                  14,
                  Ui.MUTED));
          for (JSONObject t : all) if (!t.optBoolean("done")) row(a, p, t, () -> {});
          Ui.space(p, 12);
          p.addView(
              Ui.button(
                  a,
                  "Pick tomorrow’s top three",
                  true,
                  () -> priorities(a, LocalDate.now().plusDays(1).toString())));
          p.addView(
              Ui.action(
                  a,
                  "Tomorrow’s list",
                  () -> list(a, LocalDate.now().plusDays(1).toString(), null)));
          p.addView(Ui.action(a, "Write a reflection", journal));
          p.addView(
              Ui.action(
                  a,
                  "Finish daily check",
                  () -> {
                    Ui.closeDialogs(a);
                    change(
                        a,
                        d ->
                            Engine.put(
                                Engine.day(d, LocalDate.now()),
                                "closingAt",
                                System.currentTimeMillis()));
                    Ui.toast(a, "Daily check saved.");
                  }));
        });
  }

  static void restart(MainActivity a) {
    Ui.sheet(
        a,
        "A fresh start",
        p -> {
          int count = Planner.staleCount(Store.read(a), LocalDate.now());
          p.addView(
              Ui.text(
                  a,
                  count
                      + " older unfinished to-dos. Review them individually or park them in Inbox"
                      + " and start with today.",
                  15,
                  Ui.MUTED));
          for (JSONObject t : Planner.todos(Store.read(a), null, null, false))
            if (!t.optString("date").isEmpty()
                && LocalDate.parse(t.optString("date")).isBefore(LocalDate.now()))
              row(a, p, t, () -> {});
          p.addView(
              Ui.button(
                  a,
                  "Start fresh today",
                  true,
                  () ->
                      Ui.confirm(
                          a,
                          "Start fresh today?",
                          "Older unfinished to-dos go to Inbox. Older unfinished activities become"
                              + " excused. Today, completed work and history stay intact.",
                          () -> {
                            Ui.closeDialogs(a);
                            change(
                                a,
                                d ->
                                    Planner.restart(
                                        d, LocalDate.now(), System.currentTimeMillis()));
                          })));
        });
  }

  static void preferences(MainActivity a) {
    JSONObject d = Store.read(a);
    final Dialog[] dialog = new Dialog[1];
    dialog[0] =
        Ui.sheet(
            a,
            "Planning preferences",
            p -> {
              EditText buffer =
                  Ui.input(a, "Minutes", String.valueOf(d.optInt("bufferMinutes", 5)));
              buffer.setInputType(InputType.TYPE_CLASS_NUMBER);
              Ui.field(p, "BUFFER BETWEEN ACTIVITIES", buffer);
              final boolean[] closing = {d.optBoolean("closingEnabled")};
              Ui.toggle(p, "Daily closing reminder", closing[0], v -> closing[0] = v);
              final int[] minute = {d.optInt("closingMinute", 1260)};
              TextView time = Ui.button(a, Engine.time(minute[0]), false, () -> {});
              time.setOnClickListener(
                  v ->
                      a.pickTime(
                          minute[0],
                          m -> {
                            minute[0] = m;
                            time.setText(Engine.time(m));
                          }));
              Ui.field(p, "CLOSING TIME", time);
              p.addView(
                  Ui.text(
                      a,
                      "For timely alerts, allow notifications and precise schedule alerts in"
                          + " Settings. Outings postpone closing and linked activity reminders"
                          + " until you return.",
                      13,
                      Ui.MUTED));
              p.addView(
                  Ui.button(
                      a,
                      "Save preferences",
                      true,
                      () -> {
                        try {
                          int b = Integer.parseInt(buffer.getText().toString());
                          if (b < 0 || b > 120) throw new NumberFormatException();
                          dialog[0].dismiss();
                          change(
                              a,
                              x -> {
                                Engine.put(x, "bufferMinutes", b);
                                Engine.put(x, "closingEnabled", closing[0]);
                                Engine.put(x, "closingMinute", minute[0]);
                              });
                          if (closing[0]) reminderPermission(a);
                        } catch (NumberFormatException e) {
                          Ui.toast(a, "Choose a buffer from 0 to 120 minutes.");
                        }
                      }));
              p.addView(Ui.action(a, "Review older work / start fresh", () -> restart(a)));
              p.addView(
                  Ui.action(
                      a,
                      "Reset today’s timetable",
                      () ->
                          Ui.confirm(
                              a,
                              "Clear unfinished activities today?",
                              "Completed and started activities, to-dos, templates and history stay"
                                  + " saved. Recurring activities on other days are unchanged.",
                              () -> {
                                Ui.closeDialogs(a);
                                change(
                                    a,
                                    x -> {
                                      JSONArray tasks =
                                          Engine.array(Engine.day(x, LocalDate.now()), "tasks");
                                      for (int i = tasks.length() - 1; i >= 0; i--) {
                                        JSONObject t = tasks.optJSONObject(i);
                                        if ("pending".equals(t.optString("status"))
                                            && t.optLong("focusedMs") == 0
                                            && !t.optString("id")
                                                .equals(
                                                    Engine.object(x, "focus").optString("taskId")))
                                          tasks.remove(i);
                                      }
                                      Engine.put(Engine.day(x, LocalDate.now()), "dayEdited", true);
                                      Engine.history(
                                          x,
                                          "Reset unfinished activities for today",
                                          System.currentTimeMillis());
                                    });
                              })));
            });
  }

  static void reminderPermission(MainActivity a) {
    if (!Store.read(a).optBoolean("reminders", true)) {
      Ui.toast(a, "Reminders are off. Enable them in Profile → Settings.");
      return;
    }
    PlannerNotifications.channel(a);
    if (android.os.Build.VERSION.SDK_INT >= 33
        && a.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
            != android.content.pm.PackageManager.PERMISSION_GRANTED)
      a.requestPermissions(new String[] {android.Manifest.permission.POST_NOTIFICATIONS}, 10);
    else if (!a.getSystemService(NotificationManager.class).areNotificationsEnabled())
      Ui.toast(a, "Notifications are disabled for FORGE. Enable them in phone settings.");
  }
}
