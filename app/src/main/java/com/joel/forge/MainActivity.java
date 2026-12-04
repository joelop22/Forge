package com.joel.forge;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.*;
import org.json.*;

public class MainActivity extends Activity {
  private int tab = 0;
  private LocalDate selectedDate = LocalDate.now();
  private LinearLayout body;
  private JSONObject data;
  private TextView liveTimer;
  private final Handler handler = new Handler(Looper.getMainLooper());
  private boolean manage, routeOpened, onboardingOpened;
  private ScrollView scroll;
  private final Runnable tick =
      new Runnable() {
        public void run() {
          updateLive();
          handler.postDelayed(this, 1000);
        }
      };

  @Override
  public void onCreate(Bundle state) {
    super.onCreate(state);
    if (state != null) {
      tab = state.getInt("tab");
      selectedDate = LocalDate.parse(state.getString("date", Engine.date()));
    }
    manage = getIntent().getBooleanExtra("manage", false);
    render();
  }

  @Override
  protected void onSaveInstanceState(Bundle out) {
    super.onSaveInstanceState(out);
    out.putInt("tab", tab);
    out.putString("date", selectedDate.toString());
  }

  @Override
  protected void onNewIntent(Intent i) {
    super.onNewIntent(i);
    setIntent(i);
    manage = i.getBooleanExtra("manage", false);
    routeOpened = false;
    render();
  }

  @Override
  protected void onResume() {
    super.onResume();
    render();
    handler.removeCallbacks(tick);
    handler.post(tick);
    Scheduler.schedule(this);
    data = Store.read(this);
    if (!data.optBoolean("onboarded") && !onboardingOpened) {
      onboardingOpened = true;
      onboarding();
    } else if (Engine.sleeping(data, ZonedDateTime.now())
        && !Engine.bypass(data, System.currentTimeMillis())
        && !manage) {
      startActivity(new Intent(this, SleepActivity.class));
    }
    if ("settings".equals(getIntent().getStringExtra("route")) && !routeOpened) {
      routeOpened = true;
      settings();
    }
  }

  @Override
  protected void onPause() {
    handler.removeCallbacks(tick);
    super.onPause();
  }

  private void edit(Consumer<JSONObject> action) {
    try {
      Store.edit(this, action);
      render();
    } catch (Exception e) {
      Ui.toast(this, "Could not save: " + e.getMessage());
    }
  }

  private void render() {
    data = Store.read(this);
    liveTimer = null;
    LinearLayout root = Ui.col(this);
    root.setBackgroundColor(Ui.BG);
    setContentView(root);
    Ui.insets(this, root);
    scroll = new ScrollView(this);
    scroll.setFillViewport(true);
    scroll.setClipToPadding(false);
    body = Ui.col(this);
    Ui.pad(body, 20, 12, 20, 20);
    scroll.addView(body);
    root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
    if (Engine.bypass(data, System.currentTimeMillis())) {
      LinearLayout banner = Ui.panel(this);
      banner.addView(Ui.bold(this, "Emergency access is active", 14, Ui.MINT));
      banner.addView(Ui.text(this, "All FORGE restrictions are paused. No penalty.", 12, Ui.MUTED));
      banner.addView(
          Ui.action(
              this,
              "Resume restrictions",
              () -> {
                edit(d -> Engine.put(d, "overrideUntil", 0));
                if (Engine.sleeping(Store.read(this), ZonedDateTime.now()))
                  startActivity(new Intent(this, SleepActivity.class));
              }));
      Ui.addPanel(body, banner);
    }
    switch (tab) {
      case 0:
        today();
        break;
      case 1:
        schedule();
        break;
      case 2:
        rules();
        break;
      case 3:
        goals();
        break;
      case 4:
        progress();
        break;
      default:
        tab = 0;
        today();
    }
    LinearLayout nav = Ui.row(this);
    nav.setBackgroundColor(Ui.BG);
    Ui.pad(nav, 8, 6, 8, 4);
    String[] titles = {"Today", "Schedule", "Rules", "Goals", "Progress"},
        icons = {"today", "schedule", "rules", "goals", "progress"};
    for (int i = 0; i < 5; i++) {
      final int index = i;
      LinearLayout item = Ui.col(this);
      item.setGravity(Gravity.CENTER);
      item.setMinimumHeight(Ui.dp(this, 58));
      item.addView(Ui.icon(this, icons[i], 22, i == tab ? Ui.MINT : Ui.MUTED));
      Ui.space(item, 4);
      item.addView(Ui.text(this, titles[i], 11, i == tab ? Ui.MINT : Ui.MUTED));
      item.setContentDescription(titles[i]);
      item.setOnClickListener(
          v -> {
            tab = index;
            render();
          });
      nav.addView(item, new LinearLayout.LayoutParams(0, -2, 1));
    }
    root.addView(nav);
    updateLive();
  }

  private void header(String title, String subtitle) {
    LinearLayout row = Ui.row(this);
    Ui.grow(row, Ui.bold(this, title, 27, Ui.TEXT));
    LinearLayout gear = Ui.col(this);
    gear.setGravity(Gravity.CENTER);
    gear.addView(Ui.icon(this, "settings", 24, Ui.MUTED));
    gear.setContentDescription("Settings");
    gear.setOnClickListener(v -> settings());
    row.addView(gear, new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48)));
    body.addView(row);
    if (!subtitle.isEmpty()) body.addView(Ui.text(this, subtitle, 14, Ui.MUTED));
    Ui.space(body, 22);
  }

  private void today() {
    int h = LocalTime.now().getHour();
    String greeting = h < 12 ? "Good morning" : h < 17 ? "Good afternoon" : "Good evening";
    header(
        greeting + ", " + data.optString("name", "Joel"),
        LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)));
    long now = System.currentTimeMillis();
    JSONObject outing = Engine.object(data, "outing");
    if (Engine.outing(data, now)) {
      LinearLayout panel = Ui.panel(this);
      panel.addView(Ui.icon(this, "arrow", 26, Ui.MINT));
      Ui.label(panel, "PLANS ADJUSTED");
      panel.addView(Ui.bold(this, outing.optString("reason", "Outing"), 25, Ui.TEXT));
      panel.addView(Ui.text(this, "Until " + epochTime(outing.optLong("end")), 16, Ui.MUTED));
      Ui.space(panel, 16);
      Ui.buttons(
          panel,
          Ui.button(
              this,
              "I’m back",
              true,
              () ->
                  edit(
                      d -> {
                        Engine.put(Engine.object(d, "outing"), "end", System.currentTimeMillis());
                        Engine.history(d, "Returned from outing", System.currentTimeMillis());
                      })),
          Ui.button(this, "Extend", false, this::extendOuting));
      Ui.addPanel(body, panel);
    } else {
      JSONObject current = Engine.current(data, LocalDateTime.now());
      if (current == null) {
        LinearLayout p = Ui.panel(this);
        p.addView(Ui.bold(this, "Room to breathe.", 25, Ui.TEXT));
        p.addView(
            Ui.text(
                this,
                "Your day has no remaining activities. Review today or plan tomorrow.",
                14,
                Ui.MUTED));
        p.addView(Ui.action(this, "Evening review", this::review));
        Ui.addPanel(body, p);
      } else currentCard(current);
    }
    JSONObject current = Engine.current(data, LocalDateTime.now());
    JSONObject next =
        Engine.next(data, LocalDateTime.now(), current == null ? "" : current.optString("id"));
    if (next != null) {
      LinearLayout n = Ui.panel(this);
      LinearLayout row = Ui.row(this);
      Ui.grow(row, Ui.text(this, "NEXT  ·  " + next.optString("title"), 14, Ui.TEXT));
      row.addView(Ui.text(this, Engine.time(next.optInt("start")), 12, Ui.MUTED));
      n.addView(row);
      Ui.addPanel(body, n);
    }
    int[] counts = Engine.essentialCounts(data, LocalDate.now());
    LinearLayout heading = Ui.row(this);
    Ui.grow(heading, Ui.bold(this, "Daily essentials", 20, Ui.TEXT));
    heading.addView(Ui.text(this, counts[0] + " of " + counts[1], 12, Ui.MUTED));
    body.addView(heading);
    Ui.space(body, 12);
    LinearLayout essentials = Ui.panel(this);
    int essential = 0;
    for (JSONObject t : Engine.tasks(data, LocalDate.now()))
      if (t.optBoolean("essential")) {
        if (essential++ > 0) Ui.line(essentials);
        taskRow(essentials, t, LocalDate.now());
      }
    if (essential == 0)
      essentials.addView(
          Ui.text(
              this, "Mark up to three activities as essentials in your schedule.", 14, Ui.MUTED));
    Ui.addPanel(body, essentials);
    body.addView(Ui.button(this, "Plans changed", false, this::exception));
    Ui.space(body, 10);
    Ui.buttons(
        body,
        Ui.action(this, "Adjust remaining day", this::recovery),
        Ui.action(this, "Low-energy day", this::lowEnergy));
    Ui.space(body, 6);
    Ui.buttons(
        body,
        Ui.action(this, "Morning launch", this::morning),
        Ui.action(this, "Evening review", this::review));
    body.addView(Ui.action(this, "Ideas for later", this::inbox));
  }

  private void currentCard(JSONObject t) {
    JSONObject f = Engine.object(data, "focus");
    boolean linked = t.optString("id").equals(f.optString("taskId"));
    String taskDate = linked ? f.optString("date") : Engine.date();
    LinearLayout p = Ui.panel(this);
    p.addView(
        Ui.text(
            this,
            (linked ? "FOCUS SESSION" : "SCHEDULED")
                + " · "
                + Engine.time(t.optInt("start"))
                + "–"
                + Engine.time(t.optInt("start") + t.optInt("duration")),
            12,
            Ui.MINT));
    Ui.space(p, 8);
    p.addView(Ui.bold(this, t.optString("title"), 27, Ui.TEXT));
    Ui.space(p, 12);
    liveTimer = Ui.bold(this, "", 30, Ui.TEXT);
    p.addView(liveTimer);
    p.addView(
        Ui.text(
            this,
            linked
                ? (f.optBoolean("small")
                    ? "Five-minute small step"
                    : f.optBoolean("running") ? "Focused time is being recorded" : "Session paused")
                : Engine.status(data, t, LocalDateTime.now())
                    + " · "
                    + t.optInt("duration")
                    + " minutes planned",
            13,
            Ui.MUTED));
    Ui.space(p, 16);
    Runnable start =
        () ->
            edit(
                d ->
                    Engine.startFocus(
                        d, taskDate, t.optString("id"), false, System.currentTimeMillis()));
    Ui.buttons(
        p,
        Ui.button(
            this,
            linked && f.optBoolean("running") ? "Pause" : linked ? "Resume" : "Start",
            true,
            () -> {
              if (linked && f.optBoolean("running"))
                edit(d -> Engine.pauseFocus(d, System.currentTimeMillis()));
              else start.run();
            }),
        Ui.button(
            this,
            linked && f.optBoolean("small") ? "Finish small step" : "Finish",
            false,
            () -> finishTask(taskDate, t.optString("id"))));
    p.addView(Ui.action(this, "Task details", () -> taskDetails(taskDate, t.optString("id"))));
    Ui.addPanel(body, p);
  }

  private void updateLive() {
    JSONObject d = Store.read(this);
    if (d.optBoolean("onboarded")
        && !manage
        && Engine.sleeping(d, ZonedDateTime.now())
        && !Engine.bypass(d, System.currentTimeMillis())) {
      startActivity(new Intent(this, SleepActivity.class));
      return;
    }
    if (liveTimer == null) return;
    JSONObject f = Engine.object(d, "focus");
    if (f.optString("taskId").isEmpty()) liveTimer.setText("Ready when you are");
    else {
      long left = f.optLong("targetMs") - Engine.elapsed(f, System.currentTimeMillis());
      liveTimer.setText(
          left > 0 ? Engine.duration(left + 59999) + " left" : "Session time reached");
    }
  }

  private void finishTask(String date, String id) {
    JSONObject d = Store.read(this);
    JSONObject task = Engine.findTask(d, date, id);
    if (task == null) return;
    Ui.confirm(
        this,
        "Finish activity?",
        "Record “"
            + task.optString("title")
            + "” as "
            + (Engine.object(d, "focus").optBoolean("small") ? "a small step" : "completed")
            + "?",
        () -> edit(x -> Engine.complete(x, date, id, System.currentTimeMillis())));
  }

  private void schedule() {
    if (!Engine.object(data, "days").has(selectedDate.toString())) {
      Store.edit(this, d -> Engine.day(d, selectedDate));
      data = Store.read(this);
    }
    header(
        "Your schedule",
        selectedDate.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)));
    Ui.buttons(
        body,
        Ui.button(
            this,
            "Today",
            selectedDate.equals(LocalDate.now()),
            () -> {
              selectedDate = LocalDate.now();
              render();
            }),
        Ui.button(
            this,
            "Tomorrow",
            selectedDate.equals(LocalDate.now().plusDays(1)),
            () -> {
              selectedDate = LocalDate.now().plusDays(1);
              render();
            }),
        Ui.button(
            this,
            "Date",
            false,
            () ->
                new DatePickerDialog(
                        this,
                        (v, y, m, d) -> {
                          selectedDate = LocalDate.of(y, m + 1, d);
                          render();
                        },
                        selectedDate.getYear(),
                        selectedDate.getMonthValue() - 1,
                        selectedDate.getDayOfMonth())
                    .show()));
    Ui.space(body, 14);
    JSONObject day = Engine.day(data, selectedDate);
    LinearLayout r = Ui.row(this);
    Ui.grow(
        r, Ui.button(this, day.optString("routine", "Workday") + " ▾", false, this::chooseRoutine));
    r.addView(Ui.action(this, "+ Add", () -> taskEditor(selectedDate, null, null)));
    body.addView(r);
    Ui.space(body, 8);
    if (day.optBoolean("adjusted"))
      body.addView(Ui.text(this, "Adjusted day · original changes remain in history", 12, Ui.MINT));
    body.addView(
        Ui.action(
            this,
            day.optBoolean("committed") ? "✓ Today’s plan is committed" : "Commit to this plan",
            () ->
                edit(
                    d -> {
                      Engine.put(Engine.day(d, selectedDate), "committed", true);
                      Engine.history(
                          d, "Committed to plan for " + selectedDate, System.currentTimeMillis());
                    })));
    for (JSONObject t : Engine.tasks(data, selectedDate)) {
      LinearLayout p = Ui.panel(this);
      taskRow(p, t, selectedDate);
      Ui.addPanel(body, p);
    }
    LinearLayout night = Ui.panel(this);
    LinearLayout row = Ui.row(this);
    row.addView(Ui.icon(this, "moon", 22, Ui.MINT));
    TextView l = Ui.bold(this, "  Sleep Mode", 16, Ui.TEXT);
    Ui.grow(row, l);
    row.addView(Ui.text(this, Engine.time(data.optInt("sleepStart")), 13, Ui.MUTED));
    night.addView(row);
    night.addView(
        Ui.text(
            this,
            "Until "
                + Engine.time(data.optInt("sleepEnd"))
                + " · "
                + (data.optBoolean("sleepEnabled") ? "scheduled" : "off"),
            13,
            Ui.MUTED));
    night.setOnClickListener(v -> sleepSettings());
    Ui.addPanel(body, night);
    body.addView(Ui.action(this, "Manage reusable routines", this::routines));
  }

  private void taskRow(LinearLayout parent, JSONObject t, LocalDate date) {
    LinearLayout r = Ui.row(this);
    String s = t.optString("status");
    r.addView(
        Ui.icon(
            this,
            "done".equals(s) ? "check" : "running".equals(s) ? "play" : "clock",
            22,
            "done".equals(s) || "running".equals(s) ? Ui.MINT : Ui.MUTED));
    LinearLayout info = Ui.col(this);
    Ui.pad(info, 12, 2, 4, 2);
    info.addView(
        Ui.bold(
            this,
            t.optString("title"),
            16,
            "excused".equals(s) || "moved".equals(s) ? Ui.MUTED : Ui.TEXT));
    String status =
        "pending".equals(s) && !date.equals(LocalDate.now())
            ? (date.isBefore(LocalDate.now()) ? "Missed" : "Upcoming")
            : Engine.status(data, t, date.atTime(LocalTime.now()));
    info.addView(
        Ui.text(
            this,
            Engine.time(t.optInt("start")) + " · " + t.optInt("duration") + " min · " + status,
            12,
            Ui.MUTED));
    Ui.grow(r, info);
    r.setMinimumHeight(Ui.dp(this, 52));
    r.setContentDescription(t.optString("title") + ", " + status);
    r.setOnClickListener(v -> taskDetails(date.toString(), t.optString("id")));
    parent.addView(r);
  }

  private void taskDetails(String date, String id) {
    JSONObject t = Engine.findTask(Store.read(this), date, id);
    if (t == null) return;
    final Dialog[] dialog = new Dialog[1];
    dialog[0] =
        Ui.sheet(
            this,
            t.optString("title"),
            p -> {
              p.addView(
                  Ui.text(
                      this,
                      LocalDate.parse(date).format(DateTimeFormatter.ofPattern("EEE, d MMM"))
                          + " · "
                          + Engine.time(t.optInt("start"))
                          + " · "
                          + t.optInt("duration")
                          + " minutes",
                      14,
                      Ui.MUTED));
              Ui.space(p, 16);
              if (Engine.actionable(t)) {
                Ui.buttons(
                    p,
                    Ui.button(
                        this,
                        "Start / Resume",
                        true,
                        () -> {
                          dialog[0].dismiss();
                          edit(
                              d ->
                                  Engine.startFocus(
                                      d, date, id, false, System.currentTimeMillis()));
                        }),
                    Ui.button(
                        this,
                        "Mark done",
                        false,
                        () -> {
                          dialog[0].dismiss();
                          finishTask(date, id);
                        }));
                p.addView(
                    Ui.action(
                        this,
                        "Start the 5-minute version",
                        () -> {
                          dialog[0].dismiss();
                          edit(
                              d ->
                                  Engine.startFocus(d, date, id, true, System.currentTimeMillis()));
                        }));
              }
              JSONArray checklist = Engine.array(t, "checklist"),
                  done = Engine.array(t, "checklistDone");
              if (checklist.length() > 0) {
                Ui.label(p, "CHECKLIST");
                for (int i = 0; i < checklist.length(); i++) {
                  final String item = checklist.optString(i);
                  CheckBox cb = new CheckBox(this);
                  cb.setText(item);
                  cb.setTextColor(Ui.TEXT);
                  cb.setChecked(contains(done, item));
                  cb.setMinHeight(Ui.dp(this, 48));
                  cb.setOnCheckedChangeListener(
                      (b, v) ->
                          Store.edit(
                              this,
                              d -> {
                                JSONObject task = Engine.findTask(d, date, id);
                                JSONArray arr = Engine.array(task, "checklistDone");
                                toggleArray(arr, item, v);
                              }));
                  p.addView(cb);
                }
              }
              Ui.label(p, "RECORDED FOCUS");
              p.addView(
                  Ui.text(this, Engine.duration(t.optLong("focusedMs")) + " saved", 16, Ui.TEXT));
              String goal = t.optString("goalId");
              for (int i = 0; i < Engine.array(data, "goals").length(); i++) {
                JSONObject g = Engine.array(data, "goals").optJSONObject(i);
                if (g.optString("id").equals(goal))
                  p.addView(Ui.text(this, "Goal: " + g.optString("title"), 14, Ui.MINT));
              }
              Ui.space(p, 14);
              p.addView(
                  Ui.button(
                      this,
                      "Edit activity",
                      false,
                      () -> {
                        dialog[0].dismiss();
                        taskEditor(LocalDate.parse(date), t, null);
                      }));
              if (!Engine.actionable(t)) {
                p.addView(
                    Ui.text(
                        this,
                        "This activity’s recorded outcome is kept in your history.",
                        13,
                        Ui.MUTED));
                return;
              }
              p.addView(
                  Ui.action(
                      this,
                      "Move to tomorrow",
                      () ->
                          reason(
                              "Move activity",
                              r -> {
                                dialog[0].dismiss();
                                edit(
                                    d ->
                                        Engine.moveTomorrow(
                                            d,
                                            Engine.findTask(d, date, id),
                                            LocalDate.parse(date),
                                            r,
                                            System.currentTimeMillis()));
                              })));
              p.addView(
                  Ui.action(
                      this,
                      "Excuse / skip activity",
                      () ->
                          reason(
                              "Reason for skipping",
                              r -> {
                                dialog[0].dismiss();
                                edit(
                                    d -> {
                                      if (id.equals(Engine.object(d, "focus").optString("taskId")))
                                        Engine.settleFocus(d, System.currentTimeMillis());
                                      JSONObject x = Engine.findTask(d, date, id);
                                      Engine.put(x, "status", "excused");
                                      Engine.put(x, "reason", r);
                                      Engine.put(
                                          Engine.day(d, LocalDate.parse(date)), "adjusted", true);
                                      Engine.history(
                                          d,
                                          "Excused: " + x.optString("title") + " · " + r,
                                          System.currentTimeMillis());
                                    });
                              })));
              p.addView(
                  Ui.action(
                      this,
                      "Take a 5-minute break",
                      () -> {
                        dialog[0].dismiss();
                        edit(
                            d -> {
                              Engine.pauseFocus(d, System.currentTimeMillis());
                              Engine.put(d, "breakUntil", System.currentTimeMillis() + 300000);
                            });
                      }));
            });
  }

  private void taskEditor(LocalDate date, JSONObject existing, String routine) {
    final Dialog[] dialog = new Dialog[1];
    JSONObject initial =
        existing == null
            ? Engine.task("", Math.min(1380, Engine.minute(LocalTime.now()) + 5), 30, false)
            : Engine.copy(existing);
    dialog[0] =
        Ui.sheet(
            this,
            existing == null ? "New activity" : "Edit activity",
            p -> {
              EditText title = Ui.input(this, "Activity name", initial.optString("title"));
              Ui.field(p, "ACTIVITY", title);
              final int[] start = {initial.optInt("start")};
              TextView time = Ui.button(this, Engine.time(start[0]), false, () -> {});
              time.setOnClickListener(
                  v ->
                      pickTime(
                          start[0],
                          m -> {
                            start[0] = m;
                            time.setText(Engine.time(m));
                          }));
              Ui.field(p, "START TIME", time);
              EditText minutes =
                  Ui.input(this, "Minutes", String.valueOf(initial.optInt("duration", 30)));
              minutes.setInputType(InputType.TYPE_CLASS_NUMBER);
              Ui.field(p, "DURATION IN MINUTES", minutes);
              final boolean[] essential = {initial.optBoolean("essential")};
              Ui.toggle(p, "Daily essential (up to 3)", essential[0], v -> essential[0] = v);
              JSONArray goals = Engine.array(Store.read(this), "goals");
              String[] labels = new String[goals.length() + 1];
              labels[0] = "No linked goal";
              int gi = 0;
              for (int i = 0; i < goals.length(); i++) {
                JSONObject g = goals.optJSONObject(i);
                labels[i + 1] = g.optString("title");
                if (g.optString("id").equals(initial.optString("goalId"))) gi = i + 1;
              }
              Spinner goal = Ui.select(p, "LINK TO A GOAL", labels, gi);
              EditText checklist =
                  Ui.input(
                      this, "One step per line", join(Engine.array(initial, "checklist"), "\n"));
              checklist.setSingleLine(false);
              checklist.setMinLines(2);
              Ui.field(p, "OPTIONAL CHECKLIST", checklist);
              Spinner repeats =
                  routine == null
                      ? Ui.select(
                          p,
                          "REPEAT",
                          new String[] {"Only this date", "Every day", "Weekdays", "Weekends"},
                          0)
                      : null;
              Ui.space(p, 20);
              p.addView(
                  Ui.button(
                      this,
                      "Save activity",
                      true,
                      () -> {
                        try {
                          String name = title.getText().toString().trim();
                          int len = Integer.parseInt(minutes.getText().toString());
                          JSONObject candidate = Engine.copy(initial);
                          Engine.put(candidate, "title", name);
                          Engine.put(candidate, "start", start[0]);
                          Engine.put(candidate, "duration", len);
                          Engine.put(candidate, "essential", essential[0]);
                          Engine.put(
                              candidate,
                              "goalId",
                              goal.getSelectedItemPosition() == 0
                                  ? ""
                                  : goals
                                      .optJSONObject(goal.getSelectedItemPosition() - 1)
                                      .optString("id"));
                          Engine.put(candidate, "checklist", lines(checklist.getText().toString()));
                          Engine.validateTask(candidate);
                          JSONArray tasks =
                              routine == null
                                  ? Engine.array(Engine.day(Store.read(this), date), "tasks")
                                  : Engine.object(Store.read(this), "routines")
                                      .optJSONArray(routine);
                          int count = 0;
                          for (int i = 0; i < tasks.length(); i++) {
                            JSONObject x = tasks.optJSONObject(i);
                            if (x.optBoolean("essential")
                                && !x.optString("id").equals(initial.optString("id"))) count++;
                          }
                          if (essential[0] && count >= 3) {
                            Ui.toast(this, "Choose up to three essentials. Unmark another first.");
                            return;
                          }
                          for (int i = 0; i < tasks.length(); i++) {
                            JSONObject x = tasks.optJSONObject(i);
                            if (x.optString("id").equals(initial.optString("id"))
                                || !Engine.actionable(x)) continue;
                            int a = x.optInt("start"), b = a + x.optInt("duration");
                            if (start[0] < b && start[0] + len > a) {
                              Ui.toast(
                                  this,
                                  "Overlaps with "
                                      + x.optString("title")
                                      + ". Choose another time.");
                              return;
                            }
                          }
                          Consumer<String> save =
                              why -> {
                                dialog[0].dismiss();
                                edit(
                                    d -> {
                                      JSONArray list =
                                          routine == null
                                              ? Engine.array(Engine.day(d, date), "tasks")
                                              : Engine.object(d, "routines").optJSONArray(routine);
                                      replaceTask(list, candidate);
                                      Engine.history(
                                          d,
                                          "Saved activity: "
                                              + name
                                              + (why.isEmpty() ? "" : " · " + why),
                                          System.currentTimeMillis());
                                      if (repeats != null
                                          && repeats.getSelectedItemPosition() > 0) {
                                        int mask =
                                            repeats.getSelectedItemPosition() == 1
                                                ? 127
                                                : repeats.getSelectedItemPosition() == 2 ? 31 : 96;
                                        Engine.addRecurring(d, candidate, mask, date);
                                      }
                                    });
                              };
                          if (routine == null
                              && existing != null
                              && Store.read(this).optBoolean("strict")
                              && Engine.day(Store.read(this), date).optBoolean("committed"))
                            reason("Why change the committed plan?", save);
                          else save.accept("");
                        } catch (Exception e) {
                          Ui.toast(
                              this,
                              e.getMessage() == null
                                  ? "Check the activity details."
                                  : e.getMessage());
                        }
                      }));
            });
  }

  private void chooseRoutine() {
    String[] names = Engine.keys(Engine.object(data, "routines")).toArray(new String[0]);
    Arrays.sort(names);
    new AlertDialog.Builder(this)
        .setTitle("Use a routine")
        .setItems(
            names,
            (di, which) ->
                Ui.confirm(
                    this,
                    "Use " + names[which] + "?",
                    "Only pending activities are replaced. Completed, excused, rescheduled and"
                        + " started activities remain in history.",
                    () ->
                        edit(
                            d ->
                                Engine.applyRoutine(
                                    d, selectedDate, names[which], System.currentTimeMillis()))))
        .show();
  }

  private void routines() {
    Ui.sheet(
        this,
        "Reusable routines",
        p -> {
          String[] names =
              Engine.keys(Engine.object(Store.read(this), "routines")).toArray(new String[0]);
          Arrays.sort(names);
          for (String name : names)
            p.addView(Ui.button(this, name, false, () -> routineDetails(name)));
          Ui.space(p, 12);
          EditText name = Ui.input(this, "New routine name", "");
          p.addView(name);
          p.addView(
              Ui.action(
                  this,
                  "Create empty routine",
                  () -> {
                    String n = name.getText().toString().trim();
                    if (n.isEmpty() || Engine.object(Store.read(this), "routines").has(n)) {
                      Ui.toast(this, "Enter a new routine name.");
                      return;
                    }
                    edit(d -> Engine.put(Engine.object(d, "routines"), n, new JSONArray()));
                    routineDetails(n);
                  }));
        });
  }

  private void routineDetails(String name) {
    Ui.sheet(
        this,
        name,
        p -> {
          JSONArray a = Engine.object(Store.read(this), "routines").optJSONArray(name);
          if (a != null)
            for (int i = 0; i < a.length(); i++) {
              JSONObject t = a.optJSONObject(i);
              LinearLayout r = Ui.row(this);
              Ui.grow(
                  r,
                  Ui.action(
                      this,
                      Engine.time(t.optInt("start")) + " · " + t.optString("title"),
                      () -> taskEditor(selectedDate, t, name)));
              r.addView(
                  Ui.action(
                      this,
                      "Remove",
                      () ->
                          Ui.confirm(
                              this,
                              "Remove template activity?",
                              "Existing daily history stays saved.",
                              () ->
                                  edit(
                                      d -> {
                                        JSONArray x =
                                            Engine.object(d, "routines").optJSONArray(name);
                                        for (int k = x.length() - 1; k >= 0; k--)
                                          if (x.optJSONObject(k)
                                              .optString("id")
                                              .equals(t.optString("id"))) x.remove(k);
                                      }))));
              p.addView(r);
            }
          p.addView(
              Ui.button(this, "+ Add activity", true, () -> taskEditor(selectedDate, null, name)));
        });
  }

  private void rules() {
    header("My rules", "Small commitments. Consistent action.");
    LocalDate start =
        LocalDate.now()
            .with(
                java.time.temporal.TemporalAdjusters.previousOrSame(
                    DayOfWeek.of(data.optInt("weekStart", 1))));
    body.addView(
        Ui.text(
            this,
            "Week of "
                + start.format(DateTimeFormatter.ofPattern("d MMM"))
                + " · resets "
                + DayOfWeek.of(data.optInt("weekStart", 1))
                    .getDisplayName(java.time.format.TextStyle.FULL, Locale.ENGLISH),
            13,
            Ui.MUTED));
    Ui.space(body, 16);
    JSONArray rules = Engine.array(data, "rules");
    for (int i = 0; i < rules.length(); i++) {
      JSONObject rule = rules.optJSONObject(i);
      LinearLayout p = Ui.panel(this);
      LinearLayout r = Ui.row(this);
      Ui.grow(r, Ui.bold(this, rule.optString("name"), 20, Ui.TEXT));
      r.addView(Ui.action(this, "Edit", () -> ruleEditor(rule)));
      p.addView(r);
      String kind = rule.optString("kind");
      boolean screen = "screen".equals(kind), minimum = "minimum".equals(kind);
      int target = rule.optInt("target");
      long used =
          screen
              ? Apps.ruleUsage(this, rule) / 60000
              : Engine.ruleCount(data, rule, LocalDate.now());
      p.addView(
          Ui.text(
              this,
              screen
                  ? target
                      + " min daily · "
                      + (Apps.usageEnabled(this) ? used + " min used" : "usage permission required")
                  : (minimum ? "At least " : "Up to ")
                      + target
                      + (minimum ? " days" : " uses")
                      + " per "
                      + rule.optString("period"),
              13,
              Ui.MUTED));
      Ui.space(p, 10);
      p.addView(
          Ui.bold(
              this,
              screen
                  ? Math.max(0, target - used) + " min remaining"
                  : minimum
                      ? used + " of " + target + " days"
                      : Math.max(0, target - used)
                          + " available"
                          + (used > target ? " · " + (used - target) + " over limit" : ""),
              18,
              Ui.MINT));
      Ui.space(p, 12);
      if (screen) {
        p.addView(
            Ui.action(
                this,
                Apps.usageEnabled(this) ? "Choose restricted apps" : "Enable usage access",
                () -> {
                  if (Apps.usageEnabled(this))
                    appPicker(
                        "Rule apps",
                        rule.optJSONArray("packages"),
                        a ->
                            edit(
                                d -> {
                                  JSONObject found = findRule(d, rule.optString("id"));
                                  Engine.put(found, "packages", a);
                                }));
                  else
                    safeStart(
                        new Intent(
                            Settings.ACTION_USAGE_ACCESS_SETTINGS,
                            Uri.parse("package:" + getPackageName())));
                }));
      } else {
        Ui.buttons(
            p,
            Ui.button(
                this,
                minimum ? "Log today" : "Use allowance",
                true,
                () -> {
                  if (!minimum && used >= target)
                    Ui.confirm(
                        this,
                        "Weekly allowance used",
                        "Log another use honestly? This keeps the previous entries.",
                        () -> edit(d -> Engine.logRule(d, rule.optString("id"), LocalDate.now())));
                  else edit(d -> Engine.logRule(d, rule.optString("id"), LocalDate.now()));
                }),
            Ui.button(this, "History", false, () -> ruleHistory(rule)));
      }
      Ui.addPanel(body, p);
    }
    body.addView(Ui.button(this, "+ Add a rule", false, () -> ruleEditor(null)));
  }

  private JSONObject findRule(JSONObject d, String id) {
    JSONArray a = Engine.array(d, "rules");
    for (int i = 0; i < a.length(); i++)
      if (a.optJSONObject(i).optString("id").equals(id)) return a.optJSONObject(i);
    return new JSONObject();
  }

  private void ruleEditor(JSONObject existing) {
    final Dialog[] dialog = new Dialog[1];
    dialog[0] =
        Ui.sheet(
            this,
            existing == null ? "New rule" : "Edit rule",
            p -> {
              EditText name =
                  Ui.input(this, "Rule name", existing == null ? "" : existing.optString("name"));
              Ui.field(p, "NAME", name);
              String[] kinds = {"Maximum uses", "Minimum days", "Daily app minutes"};
              int kind =
                  existing == null
                      ? 0
                      : "minimum".equals(existing.optString("kind"))
                          ? 1
                          : "screen".equals(existing.optString("kind")) ? 2 : 0;
              Spinner k = Ui.select(p, "TYPE", kinds, kind);
              EditText target =
                  Ui.input(
                      this,
                      "Target",
                      existing == null ? "1" : String.valueOf(existing.optInt("target")));
              target.setInputType(InputType.TYPE_CLASS_NUMBER);
              Ui.field(p, "TARGET", target);
              Spinner period =
                  Ui.select(
                      p,
                      "PERIOD",
                      new String[] {"Week", "Day"},
                      existing != null && "day".equals(existing.optString("period")) ? 1 : 0);
              Ui.space(p, 18);
              p.addView(
                  Ui.button(
                      this,
                      "Save rule",
                      true,
                      () -> {
                        try {
                          int t = Integer.parseInt(target.getText().toString());
                          String title = name.getText().toString().trim();
                          if (t < 1 || t > 1440 || title.isEmpty()) {
                            Ui.toast(this, "Enter a name and a target from 1 to 1440.");
                            return;
                          }
                          JSONObject rule =
                              existing == null
                                  ? Engine.rule(title, "limit", t, "week")
                                  : Engine.copy(existing);
                          Engine.put(rule, "name", title);
                          Engine.put(
                              rule,
                              "kind",
                              k.getSelectedItemPosition() == 0
                                  ? "limit"
                                  : k.getSelectedItemPosition() == 1 ? "minimum" : "screen");
                          Engine.put(
                              rule,
                              "period",
                              k.getSelectedItemPosition() == 2
                                  ? "day"
                                  : period.getSelectedItemPosition() == 0 ? "week" : "day");
                          Engine.put(rule, "target", t);
                          dialog[0].dismiss();
                          edit(d -> replaceTask(Engine.array(d, "rules"), rule));
                          if (k.getSelectedItemPosition() == 2)
                            appPicker(
                                "Apps for " + title,
                                new JSONArray(),
                                a ->
                                    edit(
                                        d ->
                                            Engine.put(
                                                findRule(d, rule.optString("id")), "packages", a)));
                        } catch (Exception e) {
                          Ui.toast(this, "Enter a valid whole number.");
                        }
                      }));
              if (existing != null)
                p.addView(
                    Ui.action(
                        this,
                        "Archive rule",
                        () ->
                            Ui.confirm(
                                this,
                                "Archive rule?",
                                "Its log entries stay in your backup and history.",
                                () -> {
                                  dialog[0].dismiss();
                                  edit(
                                      d -> {
                                        JSONArray a = Engine.array(d, "rules");
                                        for (int i = a.length() - 1; i >= 0; i--)
                                          if (a.optJSONObject(i)
                                              .optString("id")
                                              .equals(existing.optString("id"))) a.remove(i);
                                      });
                                })));
            });
  }

  private void ruleHistory(JSONObject rule) {
    Ui.sheet(
        this,
        rule.optString("name") + " history",
        p -> {
          JSONArray logs = Engine.array(Store.read(this), "ruleLogs");
          boolean found = false;
          for (int i = logs.length() - 1; i >= 0; i--) {
            JSONObject log = logs.optJSONObject(i);
            if (!log.optString("ruleId").equals(rule.optString("id"))) continue;
            found = true;
            LinearLayout r = Ui.row(this);
            Ui.grow(
                r,
                Ui.text(
                    this,
                    log.optString("date") + " · " + log.optInt("amount", 1) + " use",
                    14,
                    Ui.TEXT));
            r.addView(
                Ui.action(
                    this,
                    "Correct",
                    () ->
                        Ui.confirm(
                            this,
                            "Correct accidental entry?",
                            "This removes this entry from the allowance count and records the"
                                + " correction.",
                            () ->
                                edit(
                                    d -> {
                                      JSONArray a = Engine.array(d, "ruleLogs");
                                      for (int k = a.length() - 1; k >= 0; k--)
                                        if (a.optJSONObject(k)
                                            .optString("id")
                                            .equals(log.optString("id"))) a.remove(k);
                                      Engine.history(
                                          d,
                                          "Corrected a " + rule.optString("name") + " entry",
                                          System.currentTimeMillis());
                                    }))));
            p.addView(r);
          }
          if (!found) p.addView(Ui.text(this, "No entries yet.", 15, Ui.MUTED));
        });
  }

  private void goals() {
    header("Your goals", "Give daily effort a direction.");
    JSONArray a = Engine.array(data, "goals");
    if (a.length() == 0) {
      LinearLayout p = Ui.panel(this);
      p.addView(Ui.bold(this, "Start with one meaningful goal.", 23, Ui.TEXT));
      p.addView(
          Ui.text(
              this,
              "For example: learn web development, then link coding activities to it.",
              15,
              Ui.MUTED));
      Ui.addPanel(body, p);
    }
    for (int i = 0; i < a.length(); i++) {
      JSONObject g = a.optJSONObject(i);
      LinearLayout p = Ui.panel(this);
      p.addView(Ui.bold(this, g.optString("title"), 23, Ui.TEXT));
      if (!g.optString("targetDate").isEmpty())
        p.addView(Ui.text(this, "Target: " + g.optString("targetDate"), 13, Ui.MUTED));
      JSONArray milestones = Engine.array(g, "milestones");
      int done = 0;
      for (int m = 0; m < milestones.length(); m++)
        if (milestones.optJSONObject(m).optBoolean("done")) done++;
      p.addView(Ui.text(this, done + " of " + milestones.length() + " milestones", 14, Ui.MINT));
      long focused = 0;
      int completed = 0;
      JSONObject days = Engine.object(data, "days");
      for (String date : Engine.keys(days))
        for (JSONObject t : Engine.tasks(data, LocalDate.parse(date)))
          if (g.optString("id").equals(t.optString("goalId"))) {
            focused += t.optLong("focusedMs");
            if ("done".equals(t.optString("status"))) completed++;
          }
      p.addView(
          Ui.text(
              this,
              Engine.duration(focused) + " focused · " + completed + " activities completed",
              13,
              Ui.MUTED));
      p.addView(Ui.action(this, "Open goal", () -> goalDetails(g.optString("id"))));
      Ui.addPanel(body, p);
    }
    body.addView(Ui.button(this, "+ New goal", false, () -> goalEditor(null)));
  }

  private JSONObject findGoal(JSONObject d, String id) {
    JSONArray a = Engine.array(d, "goals");
    for (int i = 0; i < a.length(); i++)
      if (id.equals(a.optJSONObject(i).optString("id"))) return a.optJSONObject(i);
    return new JSONObject();
  }

  private void goalDetails(String id) {
    JSONObject g = findGoal(Store.read(this), id);
    Ui.sheet(
        this,
        g.optString("title"),
        p -> {
          JSONArray a = Engine.array(g, "milestones");
          for (int i = 0; i < a.length(); i++) {
            JSONObject m = a.optJSONObject(i);
            CheckBox cb = new CheckBox(this);
            cb.setText(m.optString("title"));
            cb.setTextColor(Ui.TEXT);
            cb.setMinHeight(Ui.dp(this, 48));
            cb.setChecked(m.optBoolean("done"));
            cb.setOnCheckedChangeListener(
                (b, v) ->
                    edit(
                        d -> {
                          JSONArray ms = Engine.array(findGoal(d, id), "milestones");
                          for (int k = 0; k < ms.length(); k++)
                            if (ms.optJSONObject(k).optString("id").equals(m.optString("id")))
                              Engine.put(ms.optJSONObject(k), "done", v);
                        }));
            p.addView(cb);
          }
          p.addView(Ui.action(this, "Edit goal", () -> goalEditor(g)));
        });
  }

  private void goalEditor(JSONObject initial) {
    final Dialog[] dialog = new Dialog[1];
    dialog[0] =
        Ui.sheet(
            this,
            initial == null ? "New goal" : "Edit goal",
            p -> {
              EditText title =
                  Ui.input(this, "Goal name", initial == null ? "" : initial.optString("title"));
              Ui.field(p, "GOAL", title);
              EditText date =
                  Ui.input(
                      this,
                      "YYYY-MM-DD (optional)",
                      initial == null ? "" : initial.optString("targetDate"));
              Ui.field(p, "TARGET DATE", date);
              StringBuilder old = new StringBuilder();
              if (initial != null) {
                JSONArray a = Engine.array(initial, "milestones");
                for (int i = 0; i < a.length(); i++)
                  old.append(a.optJSONObject(i).optString("title")).append('\n');
              }
              EditText steps = Ui.input(this, "One milestone per line", old.toString().trim());
              steps.setSingleLine(false);
              steps.setMinLines(4);
              Ui.field(p, "MILESTONES", steps);
              Ui.space(p, 16);
              p.addView(
                  Ui.button(
                      this,
                      "Save goal",
                      true,
                      () -> {
                        try {
                          String name = title.getText().toString().trim(),
                              target = date.getText().toString().trim();
                          if (name.isEmpty()) {
                            Ui.toast(this, "Name your goal.");
                            return;
                          }
                          if (!target.isEmpty()) LocalDate.parse(target);
                          JSONObject g =
                              initial == null
                                  ? Engine.obj("id", Engine.id())
                                  : Engine.copy(initial);
                          Engine.put(g, "title", name);
                          Engine.put(g, "targetDate", target);
                          JSONArray names = lines(steps.getText().toString()),
                              milestones = new JSONArray(),
                              prior =
                                  initial == null
                                      ? new JSONArray()
                                      : Engine.array(initial, "milestones");
                          for (int i = 0; i < names.length(); i++) {
                            String n = names.optString(i);
                            JSONObject m = Engine.obj("id", Engine.id(), "title", n, "done", false);
                            for (int j = 0; j < prior.length(); j++)
                              if (prior.optJSONObject(j).optString("title").equals(n))
                                m = prior.optJSONObject(j);
                            milestones.put(m);
                          }
                          Engine.put(g, "milestones", milestones);
                          dialog[0].dismiss();
                          edit(d -> replaceTask(Engine.array(d, "goals"), g));
                        } catch (Exception e) {
                          Ui.toast(this, "Use a date like 2027-01-31.");
                        }
                      }));
            });
  }

  private void progress() {
    header("Your progress", "An honest record. A useful next step.");
    int total = 0, done = 0, excused = 0, adjusted = 0;
    long focused = 0;
    Map<String, Integer> missed = new LinkedHashMap<>();
    for (int ago = 6; ago >= 0; ago--) {
      LocalDate date = LocalDate.now().minusDays(ago);
      JSONObject day = Engine.object(data, "days").optJSONObject(date.toString());
      if (day == null) continue;
      if (day.optBoolean("adjusted")) adjusted++;
      for (JSONObject t : Engine.tasks(data, date)) {
        total++;
        String s = t.optString("status");
        if ("done".equals(s)) done++;
        if ("excused".equals(s)) excused++;
        focused += t.optLong("focusedMs");
        if (Engine.actionable(t) && date.isBefore(LocalDate.now()))
          missed.put(t.optString("title"), missed.getOrDefault(t.optString("title"), 0) + 1);
      }
    }
    LinearLayout p = Ui.panel(this);
    Ui.label(p, "LAST 7 DAYS");
    p.addView(Ui.bold(this, done + " activities completed", 25, Ui.TEXT));
    p.addView(
        Ui.text(
            this,
            Engine.duration(focused) + " focused · " + adjusted + " adjusted days",
            15,
            Ui.MINT));
    p.addView(Ui.text(this, excused + " excused · " + total + " planned activities", 13, Ui.MUTED));
    Ui.addPanel(body, p);
    Ui.label(body, "DAILY HISTORY");
    for (int ago = 0; ago < 7; ago++) {
      LocalDate date = LocalDate.now().minusDays(ago);
      JSONObject day = Engine.object(data, "days").optJSONObject(date.toString());
      if (day == null) continue;
      int[] counts = Engine.essentialCounts(data, date);
      LinearLayout row = Ui.row(this);
      Ui.grow(
          row,
          Ui.text(
              this,
              date.format(DateTimeFormatter.ofPattern("EEE, d MMM"))
                  + (day.optBoolean("adjusted") ? " · Adjusted" : ""),
              14,
              Ui.TEXT));
      row.addView(Ui.text(this, counts[0] + "/" + counts[1] + " essentials", 13, Ui.MINT));
      row.setMinimumHeight(Ui.dp(this, 48));
      row.setOnClickListener(
          v -> {
            tab = 1;
            selectedDate = date;
            render();
          });
      body.addView(row);
    }
    Ui.line(body);
    Ui.label(body, "ONE CHANGE FOR NEXT WEEK");
    String most = "";
    int count = 0;
    for (Map.Entry<String, Integer> e : missed.entrySet())
      if (e.getValue() > count) {
        most = e.getKey();
        count = e.getValue();
      }
    body.addView(
        Ui.text(
            this,
            count >= 2
                ? "“"
                    + most
                    + "” was left incomplete on "
                    + count
                    + " days. Try a shorter session or a different time."
                : "Keep your routine realistic. Review one activity that felt difficult to start.",
            16,
            Ui.TEXT));
    Ui.space(body, 18);
    body.addView(Ui.button(this, "Write weekly review", false, this::weeklyReview));
    Ui.space(body, 10);
    body.addView(Ui.button(this, "Today’s evening review", false, this::review));
    body.addView(Ui.action(this, "View change history", this::history));
    Ui.space(body, 12);
    body.addView(
        Ui.text(
            this,
            "Bedtime adherence is a routine record, not a measurement of sleep quality. Emergency"
                + " access does not reduce your progress.",
            12,
            Ui.MUTED));
  }

  private void morning() {
    final Dialog[] dialog = new Dialog[1];
    dialog[0] =
        Ui.sheet(
            this,
            "Morning launch",
            p -> {
              JSONObject d = Store.read(this);
              JSONArray steps = Engine.array(d, "morning"),
                  done = Engine.array(Engine.day(d, LocalDate.now()), "morningDone");
              for (int i = 0; i < steps.length(); i++) {
                String step = steps.optString(i);
                CheckBox cb = new CheckBox(this);
                cb.setText(step);
                cb.setTextSize(17);
                cb.setTextColor(Ui.TEXT);
                cb.setMinHeight(Ui.dp(this, 56));
                cb.setChecked(contains(done, step));
                cb.setOnCheckedChangeListener(
                    (b, v) ->
                        edit(
                            x ->
                                toggleArray(
                                    Engine.array(Engine.day(x, LocalDate.now()), "morningDone"),
                                    step,
                                    v)));
                p.addView(cb);
              }
              Ui.space(p, 16);
              p.addView(
                  Ui.action(
                      this,
                      "Edit morning steps",
                      () ->
                          textEditor(
                              "Morning checklist",
                              join(steps, "\n"),
                              text -> edit(x -> Engine.put(x, "morning", lines(text))))));
            });
  }

  private void review() {
    JSONObject review = Engine.object(Engine.day(Store.read(this), LocalDate.now()), "review");
    final Dialog[] dialog = new Dialog[1];
    dialog[0] =
        Ui.sheet(
            this,
            "Evening review",
            p -> {
              EditText win = Ui.input(this, "What went well?", review.optString("wins"));
              win.setSingleLine(false);
              Ui.field(p, "WHAT DID YOU COMPLETE?", win);
              EditText obstacle =
                  Ui.input(this, "What got in the way?", review.optString("obstacles"));
              obstacle.setSingleLine(false);
              Ui.field(p, "OBSTACLES", obstacle);
              EditText change =
                  Ui.input(this, "One adjustment for tomorrow", review.optString("change"));
              change.setSingleLine(false);
              Ui.field(p, "TOMORROW", change);
              Ui.space(p, 20);
              p.addView(
                  Ui.button(
                      this,
                      "Save review",
                      true,
                      () -> {
                        dialog[0].dismiss();
                        edit(
                            d ->
                                Engine.put(
                                    Engine.day(d, LocalDate.now()),
                                    "review",
                                    Engine.obj(
                                        "wins",
                                        win.getText().toString(),
                                        "obstacles",
                                        obstacle.getText().toString(),
                                        "change",
                                        change.getText().toString(),
                                        "at",
                                        System.currentTimeMillis())));
                      }));
            });
  }

  private void weeklyReview() {
    String key =
        LocalDate.now()
            .with(
                java.time.temporal.TemporalAdjusters.previousOrSame(
                    DayOfWeek.of(data.optInt("weekStart", 1))))
            .toString();
    textEditor(
        "Weekly review",
        Engine.object(Engine.object(Store.read(this), "weeklyReviews"), key).optString("text"),
        text ->
            edit(
                d ->
                    Engine.put(
                        Engine.object(d, "weeklyReviews"),
                        key,
                        Engine.obj("text", text, "at", System.currentTimeMillis()))));
  }

  private void inbox() {
    Ui.sheet(
        this,
        "Ideas for later",
        p -> {
          EditText note = Ui.input(this, "Capture a thought…", "");
          p.addView(note);
          p.addView(
              Ui.action(
                  this,
                  "Save idea",
                  () -> {
                    String s = note.getText().toString().trim();
                    if (!s.isEmpty()) {
                      edit(
                          d ->
                              Engine.array(d, "inbox")
                                  .put(
                                      Engine.obj(
                                          "id",
                                          Engine.id(),
                                          "text",
                                          s,
                                          "done",
                                          false,
                                          "at",
                                          System.currentTimeMillis())));
                      note.setText("");
                      Ui.toast(this, "Idea saved. Return to your activity.");
                    }
                  }));
          JSONArray a = Engine.array(Store.read(this), "inbox");
          for (int i = a.length() - 1; i >= 0; i--) {
            JSONObject n = a.optJSONObject(i);
            CheckBox cb = new CheckBox(this);
            cb.setText(n.optString("text"));
            cb.setTextColor(Ui.TEXT);
            cb.setChecked(n.optBoolean("done"));
            cb.setMinHeight(Ui.dp(this, 48));
            cb.setOnCheckedChangeListener(
                (b, v) ->
                    edit(
                        d -> {
                          JSONArray ar = Engine.array(d, "inbox");
                          for (int j = 0; j < ar.length(); j++)
                            if (ar.optJSONObject(j).optString("id").equals(n.optString("id")))
                              Engine.put(ar.optJSONObject(j), "done", v);
                        }));
            p.addView(cb);
          }
        });
  }

  private void history() {
    Ui.sheet(
        this,
        "Change history",
        p -> {
          JSONArray a = Engine.array(Store.read(this), "history");
          for (int i = a.length() - 1; i >= Math.max(0, a.length() - 100); i--) {
            JSONObject h = a.optJSONObject(i);
            p.addView(
                Ui.text(
                    this,
                    Instant.ofEpochMilli(h.optLong("at"))
                        .atZone(ZoneId.systemDefault())
                        .format(DateTimeFormatter.ofPattern("d MMM · h:mm a")),
                    11,
                    Ui.MUTED));
            p.addView(Ui.text(this, h.optString("text"), 14, Ui.TEXT));
            Ui.line(p);
          }
        });
  }

  private void reason(String title, Consumer<String> save) {
    final Dialog[] dialog = new Dialog[1];
    dialog[0] =
        Ui.sheet(
            this,
            title,
            p -> {
              EditText reason = Ui.input(this, "A short reason", "");
              p.addView(reason);
              Ui.space(p, 16);
              p.addView(
                  Ui.button(
                      this,
                      "Save change",
                      true,
                      () -> {
                        String r = reason.getText().toString().trim();
                        if (r.isEmpty()) {
                          reason.setError("Add a short reason");
                          return;
                        }
                        dialog[0].dismiss();
                        save.accept(r);
                      }));
            });
  }

  private void textEditor(String title, String value, Consumer<String> save) {
    final Dialog[] dialog = new Dialog[1];
    dialog[0] =
        Ui.sheet(
            this,
            title,
            p -> {
              EditText field = Ui.input(this, "Write here", value);
              field.setSingleLine(false);
              field.setMinLines(4);
              p.addView(field);
              Ui.space(p, 16);
              p.addView(
                  Ui.button(
                      this,
                      "Save",
                      true,
                      () -> {
                        dialog[0].dismiss();
                        save.accept(field.getText().toString());
                      }));
            });
  }

  private void pickTime(int initial, IntConsumer save) {
    TimePickerDialog t =
        new TimePickerDialog(
            this, (v, h, m) -> save.accept(h * 60 + m), initial / 60, initial % 60, false);
    t.show();
  }

  private static void replaceTask(JSONArray a, JSONObject value) {
    for (int i = 0; i < a.length(); i++)
      if (a.optJSONObject(i).optString("id").equals(value.optString("id"))) {
        try {
          a.put(i, value);
        } catch (Exception e) {
          throw new IllegalArgumentException(e);
        }
        return;
      }
    a.put(value);
  }

  static boolean contains(JSONArray a, String s) {
    if (a == null) return false;
    for (int i = 0; i < a.length(); i++) if (a.optString(i).equals(s)) return true;
    return false;
  }

  static void toggleArray(JSONArray a, String value, boolean add) {
    for (int i = a.length() - 1; i >= 0; i--) if (a.optString(i).equals(value)) a.remove(i);
    if (add) a.put(value);
  }

  static JSONArray lines(String text) {
    JSONArray a = new JSONArray();
    for (String s : text.split("\n")) if (!s.trim().isEmpty()) a.put(s.trim());
    return a;
  }

  static String join(JSONArray a, String divider) {
    StringBuilder b = new StringBuilder();
    for (int i = 0; i < a.length(); i++) {
      if (i > 0) b.append(divider);
      b.append(a.optString(i));
    }
    return b.toString();
  }

  static String epochTime(long epoch) {
    return Instant.ofEpochMilli(epoch)
        .atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH));
  }

  private void safeStart(Intent intent) {
    try {
      startActivity(intent);
    } catch (Exception e) {
      Ui.toast(this, "This setting is not available on your device.");
    }
  }

  private void exception() {
    final Dialog[] dialog = new Dialog[1];
    dialog[0] =
        Ui.sheet(
            this,
            "Plans changed",
            p -> {
              p.addView(
                  Ui.text(
                      this,
                      "Adjust the affected time. Weekly rules remain active unless you change them"
                          + " separately.",
                      14,
                      Ui.MUTED));
              Spinner type =
                  Ui.select(
                      p,
                      "WHAT CHANGED?",
                      new String[] {
                        "A few hours", "Whole day", "Returning late", "Unexpected interruption"
                      },
                      0);
              EditText why = Ui.input(this, "Outing, function, travel…", "Outing");
              Ui.field(p, "REASON", why);
              final int[] from = {Engine.minute(LocalTime.now())},
                  to = {Math.min(1439, Engine.minute(LocalTime.now()) + 180)};
              TextView starts = Ui.button(this, Engine.time(from[0]), false, () -> {});
              starts.setOnClickListener(
                  v ->
                      pickTime(
                          from[0],
                          m -> {
                            from[0] = m;
                            starts.setText(Engine.time(m));
                          }));
              Ui.field(p, "START", starts);
              TextView ends = Ui.button(this, Engine.time(to[0]), false, () -> {});
              ends.setOnClickListener(
                  v ->
                      pickTime(
                          to[0],
                          m -> {
                            to[0] = m;
                            ends.setText(Engine.time(m));
                          }));
              Ui.field(p, "RETURN TIME", ends);
              Ui.space(p, 18);
              p.addView(
                  Ui.button(
                      this,
                      "Preview adjustments",
                      true,
                      () -> {
                        int s = type.getSelectedItemPosition() == 1 ? 0 : from[0],
                            e = type.getSelectedItemPosition() == 1 ? 1440 : to[0];
                        if (e <= s && type.getSelectedItemPosition() != 1) e += 1440;
                        String reason = why.getText().toString().trim();
                        if (reason.isEmpty()) reason = "Plans changed";
                        dialog[0].dismiss();
                        exceptionPreview(s, e, reason);
                      }));
            });
  }

  private void exceptionPreview(int start, int end, String reason) {
    LocalDate date = LocalDate.now();
    JSONObject snapshot = Store.read(this);
    List<JSONObject> affected = Engine.affected(snapshot, date, start, Math.min(1440, end));
    if (end > 1440) affected.addAll(Engine.affected(snapshot, date.plusDays(1), 0, end - 1440));
    Map<String, String> actions = new LinkedHashMap<>();
    final Dialog[] dialog = new Dialog[1];
    dialog[0] =
        Ui.sheet(
            this,
            "Your adjusted plan",
            p -> {
              p.addView(Ui.bold(this, reason, 22, Ui.TEXT));
              p.addView(
                  Ui.text(
                      this,
                      Engine.time(start) + "–" + Engine.time(end) + (end > 1440 ? " tomorrow" : ""),
                      15,
                      Ui.MUTED));
              Ui.space(p, 12);
              p.addView(
                  Ui.text(
                      this,
                      "Choose what happens to each affected activity. Existing completed work is"
                          + " kept.",
                      14,
                      Ui.MUTED));
              for (JSONObject t : affected) {
                int selected = t.optBoolean("essential") ? 0 : 1;
                Spinner a =
                    Ui.select(
                        p,
                        t.optString("title"),
                        new String[] {
                          "Move to tomorrow",
                          "Excused for this outing",
                          "Keep as scheduled",
                          "5 minutes after return"
                        },
                        selected);
                String[] keys = {"move", "excuse", "keep", "shorten"};
                actions.put(t.optString("id"), keys[selected]);
                a.setOnItemSelectedListener(
                    new android.widget.AdapterView.OnItemSelectedListener() {
                      public void onItemSelected(
                          android.widget.AdapterView<?> parent, View view, int position, long id) {
                        actions.put(t.optString("id"), keys[position]);
                      }

                      public void onNothingSelected(android.widget.AdapterView<?> parent) {}
                    });
              }
              if (affected.isEmpty())
                p.addView(Ui.text(this, "No planned activities overlap this time.", 15, Ui.MINT));
              Spinner sleep =
                  Ui.select(
                      p,
                      "TONIGHT’S SLEEP MODE",
                      new String[] {
                        "Keep usual bedtime", "Start 30 minutes after return", "Skip tonight only"
                      },
                      0);
              p.addView(
                  Ui.text(
                      this,
                      "Changing tonight’s bedtime does not change your usual routine.",
                      12,
                      Ui.MUTED));
              Ui.space(p, 18);
              p.addView(
                  Ui.button(
                      this,
                      "Apply changes",
                      true,
                      () -> {
                        for (String action : actions.values())
                          if ("shorten".equals(action) && end % 1440 > 1435) {
                            Ui.toast(
                                this,
                                "There is no room for a five-minute task after this return time."
                                    + " Move or excuse it instead.");
                            return;
                          }
                        dialog[0].dismiss();
                        edit(
                            d -> {
                              Engine.exception(
                                  d, date, start, end, reason, actions, System.currentTimeMillis());
                              if (sleep.getSelectedItemPosition() != 0) {
                                JSONObject overrides = Engine.object(d, "sleepOverrides");
                                if (sleep.getSelectedItemPosition() == 2)
                                  Engine.put(overrides, date.toString(), Engine.obj("skip", true));
                                else {
                                  int bedtime = (end + 30) % 1440;
                                  LocalDate night = date.plusDays((end + 30) / 1440);
                                  if (!night.equals(date))
                                    Engine.put(
                                        overrides, date.toString(), Engine.obj("skip", true));
                                  Engine.put(
                                      overrides,
                                      night.toString(),
                                      Engine.obj(
                                          "start",
                                          bedtime,
                                          "end",
                                          d.optInt("sleepEnd"),
                                          "skip",
                                          false));
                                }
                                Engine.put(d, "sleepManualUntil", 0);
                                Engine.history(
                                    d,
                                    "Changed bedtime for this outing only",
                                    System.currentTimeMillis());
                              }
                            });
                      }));
            });
  }

  private void extendOuting() {
    JSONObject o = Engine.object(Store.read(this), "outing");
    int initial =
        Engine.minute(
            Instant.ofEpochMilli(o.optLong("end", System.currentTimeMillis()))
                .atZone(ZoneId.systemDefault())
                .toLocalTime());
    pickTime(
        initial,
        m -> {
          long end =
              LocalDate.now()
                  .atStartOfDay(ZoneId.systemDefault())
                  .plusMinutes(m)
                  .toInstant()
                  .toEpochMilli();
          if (end <= System.currentTimeMillis())
            end =
                LocalDate.now()
                    .plusDays(1)
                    .atStartOfDay(ZoneId.systemDefault())
                    .plusMinutes(m)
                    .toInstant()
                    .toEpochMilli();
          final long until = end;
          Ui.confirm(
              this,
              "Extend outing?",
              "The outing ends at "
                  + epochTime(until)
                  + ". Bedtime stays as previously chosen. Newly affected activities remain"
                  + " unchanged until you adjust them.",
              () ->
                  edit(
                      d -> {
                        Engine.put(Engine.object(d, "outing"), "end", until);
                        Engine.history(
                            d,
                            "Extended outing until " + epochTime(until),
                            System.currentTimeMillis());
                      }));
        });
  }

  private void recovery() {
    JSONObject d = Store.read(this);
    JSONArray proposal = Engine.recovery(d, LocalDateTime.now());
    final Dialog[] dialog = new Dialog[1];
    dialog[0] =
        Ui.sheet(
            this,
            "Recover the remaining day",
            p -> {
              p.addView(
                  Ui.text(
                      this,
                      "Essentials first, with five-minute transitions. Work that does not fit moves"
                          + " to tomorrow. Missed history stays recorded.",
                      14,
                      Ui.MUTED));
              Ui.space(p, 14);
              for (int i = 0; i < proposal.length(); i++) {
                JSONObject t = proposal.optJSONObject(i);
                p.addView(Ui.bold(this, t.optString("title"), 16, Ui.TEXT));
                p.addView(
                    Ui.text(
                        this,
                        "move".equals(t.optString("action"))
                            ? "Move to tomorrow"
                            : Engine.time(t.optInt("start"))
                                + " · "
                                + t.optInt("duration")
                                + " min",
                        13,
                        Ui.MUTED));
                Ui.space(p, 12);
              }
              p.addView(
                  Ui.button(
                      this,
                      "Apply recovery plan",
                      true,
                      () -> {
                        dialog[0].dismiss();
                        edit(
                            x ->
                                Engine.applyRecovery(
                                    x, LocalDate.now(), proposal, System.currentTimeMillis()));
                      }));
            });
  }

  private void lowEnergy() {
    Ui.confirm(
        this,
        "Use a low-energy plan?",
        "Remaining activities become five-minute essentials or are excused. Completed work and"
            + " change history stay saved. Your usual routine resumes tomorrow.",
        () ->
            edit(
                d -> {
                  Engine.settleFocus(d, System.currentTimeMillis());
                  int start = Engine.minute(LocalTime.now()) + 5;
                  for (JSONObject t : Engine.tasks(d, LocalDate.now()))
                    if (Engine.actionable(t)) {
                      if (t.optBoolean("essential") && start + 5 <= 1440) {
                        Engine.put(t, "duration", 5);
                        Engine.put(t, "start", start);
                        Engine.put(t, "status", "pending");
                        start += 10;
                      } else {
                        Engine.put(t, "status", "excused");
                        Engine.put(t, "reason", "Low-energy day");
                      }
                    }
                  Engine.put(Engine.day(d, LocalDate.now()), "adjusted", true);
                  Engine.history(d, "Switched to a low-energy plan", System.currentTimeMillis());
                }));
  }

  private void onboarding() {
    final Dialog[] dialog = new Dialog[1];
    dialog[0] =
        Ui.sheet(
            this,
            "Welcome to FORGE",
            p -> {
              p.addView(Ui.bold(this, "Build a day you can follow.", 25, Ui.TEXT));
              p.addView(
                  Ui.text(
                      this,
                      "Start with your usual sleep schedule. The sample routine is editable. No"
                          + " account or internet connection is needed.",
                      15,
                      Ui.MUTED));
              EditText name = Ui.input(this, "Your name", data.optString("name", "Joel"));
              Ui.field(p, "NAME", name);
              final int[] bed = {data.optInt("sleepStart", 1350)},
                  wake = {data.optInt("sleepEnd", 420)};
              TextView b = Ui.button(this, Engine.time(bed[0]), false, () -> {});
              b.setOnClickListener(
                  v ->
                      pickTime(
                          bed[0],
                          m -> {
                            bed[0] = m;
                            b.setText(Engine.time(m));
                          }));
              Ui.field(p, "BEDTIME", b);
              TextView w = Ui.button(this, Engine.time(wake[0]), false, () -> {});
              w.setOnClickListener(
                  v ->
                      pickTime(
                          wake[0],
                          m -> {
                            wake[0] = m;
                            w.setText(Engine.time(m));
                          }));
              Ui.field(p, "WAKE-UP", w);
              Ui.space(p, 16);
              p.addView(
                  Ui.button(
                      this,
                      "Create my routine",
                      true,
                      () -> {
                        if (bed[0] == wake[0] || name.getText().toString().trim().isEmpty()) {
                          Ui.toast(this, "Enter your name and different sleep and wake times.");
                          return;
                        }
                        dialog[0].dismiss();
                        edit(
                            d -> {
                              Engine.put(d, "name", name.getText().toString().trim());
                              Engine.put(d, "sleepStart", bed[0]);
                              Engine.put(d, "sleepEnd", wake[0]);
                              Engine.put(d, "onboarded", true);
                            });
                        Ui.toast(
                            this,
                            "Your sample routine is ready. Edit work hours and activities in"
                                + " Schedule.");
                      }));
            });
  }

  private void settings() {
    JSONObject snapshot = Store.read(this);
    Ui.sheet(
        this,
        "Settings",
        p -> {
          p.addView(Ui.text(this, "FORGE 1.0.0 · Native Android · Offline", 13, Ui.MUTED));
          Ui.space(p, 12);
          p.addView(Ui.button(this, "Sleep schedule & allowed apps", false, this::sleepSettings));
          Ui.space(p, 10);
          p.addView(
              Ui.button(
                  this,
                  "App guard · " + (Apps.guardEnabled(this) ? "enabled" : "not enabled"),
                  false,
                  this::guardDisclosure));
          p.addView(
              Ui.text(
                  this,
                  "The app guard is optional. Without it, schedules and widgets work, but other"
                      + " apps are not restricted.",
                  12,
                  Ui.MUTED));
          Ui.space(p, 12);
          Ui.toggle(
              p,
              "Restrict apps during focus sessions",
              snapshot.optBoolean("focusBlock"),
              v -> edit(d -> Engine.put(d, "focusBlock", v)));
          p.addView(
              Ui.action(
                  this,
                  "Choose focus-allowed apps",
                  () ->
                      appPicker(
                          "Focus-allowed apps",
                          Engine.array(Store.read(this), "focusAllowed"),
                          a -> edit(d -> Engine.put(d, "focusAllowed", a)))));
          Ui.toggle(
              p,
              "Keep a history of committed-plan changes",
              snapshot.optBoolean("strict"),
              v -> edit(d -> Engine.put(d, "strict", v)));
          Ui.toggle(
              p,
              "Activity and transition reminders",
              snapshot.optBoolean("reminders", true),
              v -> {
                edit(d -> Engine.put(d, "reminders", v));
                if (v
                    && Build.VERSION.SDK_INT >= 33
                    && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED)
                  requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, 10);
              });
          p.addView(
              Ui.action(
                  this,
                  "Enable notification permission",
                  () -> {
                    if (Build.VERSION.SDK_INT >= 33)
                      requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, 10);
                    else
                      Ui.toast(
                          this, "Notification permission is available through system settings.");
                  }));
          AlarmManager alarm = (AlarmManager) getSystemService(ALARM_SERVICE);
          boolean exact = Build.VERSION.SDK_INT < 31 || alarm.canScheduleExactAlarms();
          p.addView(
              Ui.action(
                  this,
                  "Precise schedule alerts · " + (exact ? "available" : "enable"),
                  () -> {
                    if (Build.VERSION.SDK_INT >= 31)
                      safeStart(
                          new Intent(
                              Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                              Uri.parse("package:" + getPackageName())));
                    else Ui.toast(this, "Precise alerts are available.");
                  }));
          p.addView(
              Ui.text(
                  this,
                  "If precise alerts are disabled, Android may delay reminders. The enabled app"
                      + " guard still checks the current schedule when you use your phone.",
                  12,
                  Ui.MUTED));
          p.addView(
              Ui.action(
                  this,
                  "App usage access · " + (Apps.usageEnabled(this) ? "enabled" : "optional"),
                  () ->
                      safeStart(
                          new Intent(
                              Settings.ACTION_USAGE_ACCESS_SETTINGS,
                              Uri.parse("package:" + getPackageName())))));
          p.addView(
              Ui.action(
                  this,
                  "Open system battery settings",
                  () ->
                      safeStart(
                          new Intent(
                              Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                              Uri.parse("package:" + getPackageName())))));
          Ui.line(p);
          p.addView(
              Ui.action(
                  this,
                  "Edit your name",
                  () ->
                      textEditor(
                          "Your name",
                          snapshot.optString("name"),
                          name -> {
                            if (!name.trim().isEmpty())
                              edit(d -> Engine.put(d, "name", name.trim()));
                          })));
          Spinner week =
              Ui.select(
                  p,
                  "WEEKLY RESET DAY",
                  new String[] {
                    "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"
                  },
                  snapshot.optInt("weekStart", 1) - 1);
          week.setOnItemSelectedListener(
              new AdapterView.OnItemSelectedListener() {
                boolean initialized = false;

                public void onItemSelected(AdapterView<?> a, View v, int pos, long id) {
                  if (initialized) edit(d -> Engine.put(d, "weekStart", pos + 1));
                  initialized = true;
                }

                public void onNothingSelected(AdapterView<?> a) {}
              });
          Ui.line(p);
          p.addView(
              Ui.button(
                  this,
                  "Export backup",
                  false,
                  () ->
                      safeStart(
                          new Intent(Intent.ACTION_CREATE_DOCUMENT)
                              .setType("application/json")
                              .addCategory(Intent.CATEGORY_OPENABLE)
                              .putExtra(
                                  Intent.EXTRA_TITLE, "Forge-backup-" + Engine.date() + ".json"))));
          // Document pickers need activity results rather than ordinary navigation.
          View export = p.getChildAt(p.getChildCount() - 1);
          export.setOnClickListener(
              v ->
                  startActivityForResult(
                      new Intent(Intent.ACTION_CREATE_DOCUMENT)
                          .setType("application/json")
                          .addCategory(Intent.CATEGORY_OPENABLE)
                          .putExtra(Intent.EXTRA_TITLE, "Forge-backup-" + Engine.date() + ".json"),
                      100));
          Ui.space(p, 10);
          p.addView(
              Ui.button(
                  this,
                  "Restore backup",
                  false,
                  () ->
                      startActivityForResult(
                          new Intent(Intent.ACTION_OPEN_DOCUMENT)
                              .setType("application/json")
                              .addCategory(Intent.CATEGORY_OPENABLE),
                          101)));
          Ui.space(p, 12);
          p.addView(
              Ui.text(
                  this,
                  "Your routines, rules, reviews and app selections stay on this phone. Backups are"
                      + " unencrypted JSON; save them somewhere private. FORGE does not read"
                      + " messages, screen text, passwords, contacts or call history.",
                  12,
                  Ui.MUTED));
        });
  }

  private void sleepSettings() {
    JSONObject snapshot = Store.read(this);
    final Dialog[] dialog = new Dialog[1];
    dialog[0] =
        Ui.sheet(
            this,
            "Sleep Mode",
            p -> {
              final boolean[] enabled = {snapshot.optBoolean("sleepEnabled")};
              Ui.toggle(p, "Follow sleep schedule", enabled[0], v -> enabled[0] = v);
              final int[] bed = {snapshot.optInt("sleepStart")},
                  wake = {snapshot.optInt("sleepEnd")};
              TextView bedtime = Ui.button(this, Engine.time(bed[0]), false, () -> {});
              bedtime.setOnClickListener(
                  v ->
                      pickTime(
                          bed[0],
                          m -> {
                            bed[0] = m;
                            bedtime.setText(Engine.time(m));
                          }));
              Ui.field(p, "BEDTIME", bedtime);
              TextView morning = Ui.button(this, Engine.time(wake[0]), false, () -> {});
              morning.setOnClickListener(
                  v ->
                      pickTime(
                          wake[0],
                          m -> {
                            wake[0] = m;
                            morning.setText(Engine.time(m));
                          }));
              Ui.field(p, "WAKE-UP", morning);
              Ui.label(p, "NIGHTS TO FOLLOW");
              CheckBox[] days = new CheckBox[7];
              String[] names = {
                "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"
              };
              for (int i = 0; i < 7; i++) {
                days[i] = new CheckBox(this);
                days[i].setText(names[i]);
                days[i].setTextColor(Ui.TEXT);
                days[i].setMinHeight(Ui.dp(this, 48));
                days[i].setChecked((snapshot.optInt("sleepDays", 127) & (1 << i)) != 0);
                p.addView(days[i]);
              }
              Ui.space(p, 12);
              p.addView(
                  Ui.button(
                      this,
                      "Save sleep schedule",
                      true,
                      () -> {
                        if (bed[0] == wake[0]) {
                          Ui.toast(this, "Bedtime and wake-up must be different.");
                          return;
                        }
                        int mask = 0;
                        for (int i = 0; i < 7; i++) if (days[i].isChecked()) mask |= 1 << i;
                        if (enabled[0] && mask == 0) {
                          Ui.toast(this, "Choose at least one night.");
                          return;
                        }
                        final int selected = mask;
                        dialog[0].dismiss();
                        edit(
                            d -> {
                              Engine.put(d, "sleepEnabled", enabled[0]);
                              Engine.put(d, "sleepStart", bed[0]);
                              Engine.put(d, "sleepEnd", wake[0]);
                              Engine.put(d, "sleepDays", selected);
                              Engine.history(
                                  d, "Updated usual sleep schedule", System.currentTimeMillis());
                            });
                      }));
              Ui.line(p);
              p.addView(
                  Ui.button(
                      this,
                      "Choose available apps",
                      false,
                      () ->
                          appPicker(
                              "Bedtime-allowed apps",
                              Engine.array(Store.read(this), "allowed"),
                              a -> edit(d -> Engine.put(d, "allowed", a)))));
              p.addView(
                  Ui.text(
                      this,
                      "Calling, contacts, alarms and system settings stay accessible. WhatsApp and"
                          + " Spotify are allowed by default when installed. Selected apps are"
                          + " fully usable, including any feeds inside them.",
                      13,
                      Ui.MUTED));
              p.addView(
                  Ui.action(
                      this,
                      "Preview bedtime screen",
                      () ->
                          startActivity(
                              new Intent(this, SleepActivity.class).putExtra("preview", true))));
              p.addView(
                  Ui.action(
                      this,
                      "Start Sleep Mode now",
                      () -> {
                        long end =
                            LocalDate.now()
                                .atStartOfDay(ZoneId.systemDefault())
                                .plusMinutes(wake[0])
                                .toInstant()
                                .toEpochMilli();
                        if (end <= System.currentTimeMillis())
                          end =
                              LocalDate.now()
                                  .plusDays(1)
                                  .atStartOfDay(ZoneId.systemDefault())
                                  .plusMinutes(wake[0])
                                  .toInstant()
                                  .toEpochMilli();
                        final long until = end;
                        edit(
                            d -> {
                              Engine.put(d, "sleepManualUntil", until);
                              Engine.put(d, "overrideUntil", 0);
                            });
                        dialog[0].dismiss();
                        startActivity(new Intent(this, SleepActivity.class));
                      }));
              p.addView(
                  Ui.action(
                      this,
                      "Skip the current / upcoming night",
                      () ->
                          Ui.confirm(
                              this,
                              "Skip this night?",
                              "Normal sleep scheduling resumes the next night. This does not change"
                                  + " your usual bedtime.",
                              () -> {
                                ZonedDateTime now = ZonedDateTime.now();
                                LocalDate night = now.toLocalDate();
                                if (Engine.sleepWindow(Store.read(this), now) != null
                                    && Engine.minute(now.toLocalTime())
                                        < snapshot.optInt("sleepEnd")
                                    && snapshot.optInt("sleepEnd") < snapshot.optInt("sleepStart"))
                                  night = night.minusDays(1);
                                final String key = night.toString();
                                edit(
                                    d -> {
                                      Engine.put(
                                          Engine.object(d, "sleepOverrides"),
                                          key,
                                          Engine.obj("skip", true));
                                      Engine.put(d, "sleepManualUntil", 0);
                                      Engine.history(
                                          d,
                                          "Skipped sleep schedule for night " + key,
                                          System.currentTimeMillis());
                                    });
                              })));
            });
  }

  private void guardDisclosure() {
    new AlertDialog.Builder(this)
        .setTitle("Enable FORGE’s app guard?")
        .setMessage(
            "FORGE uses Android Accessibility app-change events to identify which app is in front."
                + " It applies only the bedtime, focus and app-time rules you select by opening the"
                + " allowed-app screen.\n\n"
                + "It does not read screen text, messages, passwords, call content or contacts."
                + " Data stays on this device. Calling and Emergency Exit remain accessible. You"
                + " can disable or uninstall FORGE through system settings at any time.\n\n"
                + "On some phones, a manually installed app needs ‘Allow restricted settings’"
                + " enabled on its system App info page before accessibility can be enabled.")
        .setNegativeButton("Not now", null)
        .setPositiveButton(
            "Agree & open settings",
            (di, w) -> safeStart(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)))
        .show();
  }

  private void appPicker(String title, JSONArray selected, Consumer<JSONArray> save) {
    Set<String> chosen = new HashSet<>();
    if (selected != null)
      for (int i = 0; i < selected.length(); i++) chosen.add(selected.optString(i));
    List<Apps.App> apps = Apps.installed(this);
    Set<String> fixed = Apps.critical(this);
    final Dialog[] dialog = new Dialog[1];
    dialog[0] =
        Ui.sheet(
            this,
            title,
            p -> {
              p.addView(
                  Ui.text(
                      this,
                      title.startsWith("Apps for") || title.equals("Rule apps")
                          ? "Select apps subject to this time limit. Essential calling and system"
                              + " apps are exempt."
                          : "Select apps to allow. Calling, contacts, alarms and system settings"
                              + " remain accessible.",
                      13,
                      Ui.MUTED));
              Ui.space(p, 12);
              p.addView(
                  Ui.button(
                      this,
                      "Save selection",
                      true,
                      () -> {
                        JSONArray result = new JSONArray();
                        for (String pkg : chosen) if (!fixed.contains(pkg)) result.put(pkg);
                        dialog[0].dismiss();
                        save.accept(result);
                      }));
              Ui.space(p, 12);
              for (Apps.App app : apps) {
                LinearLayout row = Ui.row(this);
                ImageView icon = new ImageView(this);
                icon.setImageDrawable(app.icon);
                row.addView(icon, new LinearLayout.LayoutParams(Ui.dp(this, 28), Ui.dp(this, 28)));
                CheckBox cb = new CheckBox(this);
                cb.setText(app.label + (fixed.contains(app.pkg) ? " · always available" : ""));
                cb.setTextColor(Ui.TEXT);
                cb.setChecked(chosen.contains(app.pkg) || fixed.contains(app.pkg));
                cb.setEnabled(!fixed.contains(app.pkg));
                cb.setMinHeight(Ui.dp(this, 56));
                cb.setOnCheckedChangeListener(
                    (b, on) -> {
                      if (on) chosen.add(app.pkg);
                      else chosen.remove(app.pkg);
                    });
                row.addView(cb, new LinearLayout.LayoutParams(0, -2, 1));
                p.addView(row);
              }
            });
  }

  @Override
  protected void onActivityResult(int request, int result, Intent intent) {
    super.onActivityResult(request, result, intent);
    if (result != RESULT_OK || intent == null || intent.getData() == null) return;
    Uri uri = intent.getData();
    if (request == 100) {
      try (OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
        if (out == null) throw new IOException("No file selected");
        out.write(Store.read(this).toString(2).getBytes(StandardCharsets.UTF_8));
        Ui.toast(this, "Backup exported.");
      } catch (Exception e) {
        Ui.toast(this, "Could not export backup: " + e.getMessage());
      }
    }
    if (request == 101) {
      try (InputStream in = getContentResolver().openInputStream(uri)) {
        if (in == null) throw new IOException("No file selected");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] b = new byte[8192];
        int n;
        while ((n = in.read(b)) != -1) {
          bytes.write(b, 0, n);
          if (bytes.size() > 8 * 1024 * 1024) throw new IOException("Backup exceeds 8 MB");
        }
        JSONObject restored = new JSONObject(bytes.toString("UTF-8"));
        Engine.validate(restored);
        Ui.confirm(
            this,
            "Restore this backup?",
            "This replaces the current FORGE data. Export your current backup first if you need it."
                + " Active focus sessions and emergency overrides will be cleared.",
            () -> {
              Engine.put(restored, "focus", new JSONObject());
              Engine.put(restored, "overrideUntil", 0);
              Engine.put(restored, "sleepManualUntil", 0);
              Store.replace(this, restored);
              render();
              Ui.toast(this, "Backup restored.");
            });
      } catch (Exception e) {
        Ui.toast(this, "Backup was not restored: " + e.getMessage());
      }
    }
  }
}
