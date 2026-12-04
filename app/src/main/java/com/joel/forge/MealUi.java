package com.joel.forge;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.text.InputType;
import android.widget.*;
import java.time.*;
import java.util.*;
import org.json.*;

final class MealUi {
  static void details(MainActivity a, LocalDate date, String slot) {
    Ui.sheet(
        a,
        slot + " · " + date,
        p -> {
          JSONObject m = Meals.saved(Store.read(a), date, slot);
          if (m == null) {
            p.addView(Ui.text(a, "Nothing planned for this meal yet.", 16, Ui.MUTED));
            p.addView(Ui.button(a, "Choose meal", true, () -> manual(a, date, slot, null)));
            p.addView(Ui.action(a, "Generate with AI", () -> ai(a, date)));
            p.addView(Ui.action(a, "Offline suggestions", () -> draft(a, date, 1)));
          } else {
            p.addView(Ui.bold(a, m.optString("title"), 24, Ui.TEXT));
            p.addView(Ui.text(a, m.optInt("minutes", 30) + " min cooking estimate", 13, Ui.MUTED));
            Ui.label(p, "INGREDIENTS");
            p.addView(
                Ui.text(a, MainActivity.join(Engine.array(m, "ingredients"), ", "), 15, Ui.TEXT));
            if (!m.optString("notes").isEmpty()) {
              Ui.label(p, "PREPARATION NOTES");
              p.addView(Ui.text(a, m.optString("notes"), 15, Ui.TEXT));
            }
            if (m.optBoolean("eaten")) p.addView(Ui.text(a, "Logged as eaten", 14, Ui.MINT));
            p.addView(Ui.action(a, "Open meal planner", () -> open(a, date)));
          }
        });
  }

  static void open(MainActivity a, LocalDate date) {
    Ui.sheet(
        a,
        "Meals · " + date,
        p -> {
          Ui.buttons(
              p,
              Ui.action(a, "‹ Previous", () -> open(a, date.minusDays(1))),
              Ui.action(a, "Choose date", () -> PlannerUi.pickDate(a, date, v -> open(a, v))),
              Ui.action(a, "Next ›", () -> open(a, date.plusDays(1))));
          Ui.buttons(
              p,
              Ui.button(a, "Suggest today", true, () -> draft(a, date, 1)),
              Ui.button(a, "Suggest 7 days", false, () -> draft(a, date, 7)));
          Ui.buttons(
              p,
              Ui.action(a, "Food preferences", () -> preferences(a, date)),
              Ui.action(a, "Use AI", () -> ai(a, date)));
          JSONObject d = Store.read(a), rule = Meals.treatRule(d);
          if (rule != null)
            p.addView(
                Ui.text(
                    a,
                    rule.optString("name")
                        + " · "
                        + Engine.ruleCount(d, rule, date)
                        + " / "
                        + rule.optInt("target")
                        + " this "
                        + rule.optString("period"),
                    13,
                    Ui.MUTED));
          p.addView(
              Ui.text(
                  a,
                  "Cooking estimates assume ready batter or pre-cooked beans where needed.",
                  12,
                  Ui.MUTED));
          for (String slot : Meals.SLOTS) {
            Ui.space(p, 16);
            Ui.label(p, slot.toUpperCase(Locale.ROOT));
            JSONObject m = Meals.saved(d, date, slot);
            if (m == null) {
              p.addView(Ui.text(a, "Nothing planned.", 15, Ui.MUTED));
              p.addView(
                  Ui.action(
                      a,
                      "+ Add " + slot.toLowerCase(Locale.ROOT),
                      () -> manual(a, date, slot, null)));
              continue;
            }
            LinearLayout card = Ui.panel(a);
            card.addView(Ui.bold(a, m.optString("title"), 20, Ui.TEXT));
            card.addView(
                Ui.text(
                    a,
                    m.optInt("minutes", 30)
                        + " min cooking estimate · "
                        + m.optString("source", "Your meal"),
                    12,
                    Ui.MUTED));
            card.addView(
                Ui.text(a, MainActivity.join(Engine.array(m, "ingredients"), ", "), 13, Ui.MUTED));
            if (m.optBoolean("treat")) card.addView(Ui.text(a, "Treat meal", 12, Ui.MINT));
            if (m.optBoolean("eaten")) card.addView(Ui.text(a, "Logged as eaten", 13, Ui.MINT));
            else {
              Ui.buttons(
                  card,
                  Ui.action(a, "Swap", () -> swap(a, date, slot, m)),
                  Ui.action(a, "Edit", () -> manual(a, date, slot, m)));
              Ui.buttons(
                  card,
                  Ui.action(a, "Add time", () -> schedule(a, date, slot)),
                  Ui.action(
                      a,
                      "Ate this",
                      () -> {
                        Runnable apply =
                            () -> {
                              Ui.closeDialogs(a);
                              PlannerUi.change(
                                  a, x -> Meals.eaten(x, date, slot, System.currentTimeMillis()));
                              open(a, date);
                            };
                        JSONObject r = Meals.treatRule(Store.read(a));
                        if (m.optBoolean("treat")
                            && !m.optBoolean("treatLogged")
                            && r != null
                            && Engine.ruleCount(Store.read(a), r, date) >= r.optInt("target"))
                          Ui.confirm(
                              a,
                              "Treat allowance used",
                              "This goes beyond your chosen allowance. Log it anyway?",
                              apply);
                        else apply.run();
                      }));
            }
            Ui.addPanel(p, card);
          }
          p.addView(Ui.button(a, "Shopping list · next 7 days", false, () -> shopping(a, date)));
          p.addView(
              Ui.text(
                  a,
                  "Meal ideas are general suggestions. Check ingredient labels and suitability for"
                      + " your needs; these are not medical diet plans.",
                  12,
                  Ui.MUTED));
        });
  }

  static void preferences(MainActivity a, LocalDate date) {
    JSONObject prefs = Meals.preferences(Store.read(a));
    final Dialog[] dialog = new Dialog[1];
    dialog[0] =
        Ui.sheet(
            a,
            "Food preferences",
            p -> {
              Spinner diet =
                  Ui.select(
                      p,
                      "FOOD CHOICE",
                      new String[] {"Vegetarian", "Vegetarian + eggs", "Includes meat / fish"},
                      prefs.optInt("diet", 0));
              String[] cuisines = {"Kerala", "Indian", "Mixed"};
              int selected = 0;
              for (int i = 0; i < cuisines.length; i++)
                if (cuisines[i].equals(prefs.optString("cuisine", "Kerala"))) selected = i;
              Spinner cuisine = Ui.select(p, "PREFERRED CUISINE", cuisines, selected);
              Spinner budget =
                  Ui.select(
                      p,
                      "BUDGET STYLE",
                      new String[] {"Economy ingredients", "Flexible ingredients"},
                      prefs.optInt("budget", 2) - 1);
              EditText minutes =
                  Ui.input(a, "Minutes", String.valueOf(prefs.optInt("maxMinutes", 40)));
              minutes.setInputType(InputType.TYPE_CLASS_NUMBER);
              Ui.field(p, "MAXIMUM COOKING TIME", minutes);
              EditText exclude =
                  Ui.input(a, "For example: peanuts, milk", prefs.optString("exclude"));
              Ui.field(p, "INGREDIENTS TO EXCLUDE · COMMA SEPARATED", exclude);
              p.addView(
                  Ui.text(
                      a,
                      "Exclusions are matched against our listed ingredients and allergen tags."
                          + " Always check recipes and labels for hidden ingredients and"
                          + " cross-contact.",
                      12,
                      Ui.MUTED));
              EditText pantry =
                  Ui.input(a, "For example: rice, chickpeas, tomato", prefs.optString("pantry"));
              Ui.field(p, "INGREDIENTS AT HOME · OPTIONAL", pantry);
              p.addView(
                  Ui.text(
                      a,
                      "Suggestions favour these ingredients. Other ingredients may still be needed."
                          + " Budget styles are relative, not live shop prices.",
                      12,
                      Ui.MUTED));
              p.addView(
                  Ui.button(
                      a,
                      "Save preferences",
                      true,
                      () -> {
                        try {
                          int max = Integer.parseInt(minutes.getText().toString());
                          if (max < 5 || max > 180) throw new NumberFormatException();
                          JSONObject value =
                              Engine.obj(
                                  "diet",
                                  diet.getSelectedItemPosition(),
                                  "cuisine",
                                  cuisines[cuisine.getSelectedItemPosition()],
                                  "budget",
                                  budget.getSelectedItemPosition() + 1,
                                  "maxMinutes",
                                  max,
                                  "exclude",
                                  exclude.getText().toString().trim(),
                                  "pantry",
                                  pantry.getText().toString().trim());
                          dialog[0].dismiss();
                          PlannerUi.change(a, d -> Engine.put(d, "mealPreferences", value));
                          Ui.toast(a, "Food preferences saved");
                        } catch (NumberFormatException e) {
                          Ui.toast(a, "Choose a cooking time from 5 to 180 minutes.");
                        }
                      }));
            });
  }

  static void draft(MainActivity a, LocalDate date, int days) {
    try {
      preview(a, Meals.draft(Store.read(a), date, days), date);
    } catch (IllegalArgumentException e) {
      Ui.toast(a, e.getMessage());
      preferences(a, date);
    }
  }

  static void preview(MainActivity a, JSONArray draft, LocalDate date) {
    final Dialog[] dialog = new Dialog[1];
    dialog[0] =
        Ui.sheet(
            a,
            "Review meal suggestions",
            p -> {
              p.addView(
                  Ui.text(
                      a,
                      "Nothing is saved yet. These meals do not add timetable activities until you"
                          + " choose a time.",
                      14,
                      Ui.MUTED));
              for (int i = 0; i < draft.length(); i++) {
                JSONObject day = draft.optJSONObject(i);
                Ui.space(p, 16);
                p.addView(Ui.bold(a, day.optString("date"), 17, Ui.TEXT));
                for (String slot : Meals.SLOTS) {
                  JSONObject m = day.optJSONObject(slot);
                  p.addView(Ui.text(a, slot + " · " + m.optString("title"), 15, Ui.TEXT));
                  p.addView(
                      Ui.text(
                          a,
                          MainActivity.join(Engine.array(m, "ingredients"), ", "),
                          11,
                          Ui.MUTED));
                }
              }
              final boolean[] replace = {false};
              Ui.space(p, 16);
              Ui.toggle(
                  p,
                  "Replace meals already planned (eaten meals stay)",
                  false,
                  v -> replace[0] = v);
              p.addView(
                  Ui.button(
                      a,
                      "Save meal plan",
                      true,
                      () -> {
                        dialog[0].dismiss();
                        PlannerUi.change(a, d -> Meals.saveDraft(d, draft, replace[0]));
                        open(a, date);
                      }));
            });
  }

  static void swap(MainActivity a, LocalDate date, String slot, JSONObject original) {
    List<JSONObject> choices =
        Meals.suggestions(
            Meals.preferences(Store.read(a)),
            slot,
            date,
            Collections.singleton(original.optString("id")));
    Ui.sheet(
        a,
        "Swap " + slot.toLowerCase(Locale.ROOT),
        p -> {
          if (choices.isEmpty())
            p.addView(
                Ui.text(
                    a, "No matches. Adjust cooking time or enter a meal yourself.", 14, Ui.MUTED));
          int n = 0;
          for (JSONObject m : choices) {
            if (n++ >= 6) break;
            LinearLayout card = Ui.panel(a);
            card.addView(Ui.bold(a, m.optString("title"), 17, Ui.TEXT));
            card.addView(
                Ui.text(a, MainActivity.join(Engine.array(m, "ingredients"), ", "), 12, Ui.MUTED));
            card.addView(
                Ui.action(
                    a,
                    "Choose this meal",
                    () -> {
                      Ui.closeDialogs(a);
                      PlannerUi.change(a, d -> Meals.save(d, date, slot, m));
                      open(a, date);
                    }));
            Ui.addPanel(p, card);
          }
          p.addView(Ui.action(a, "Enter my own meal", () -> manual(a, date, slot, original)));
        });
  }

  static void manual(MainActivity a, LocalDate date, String slot, JSONObject existing) {
    final Dialog[] dialog = new Dialog[1];
    dialog[0] =
        Ui.sheet(
            a,
            "Your " + slot.toLowerCase(Locale.ROOT),
            p -> {
              EditText title =
                  Ui.input(a, "Meal name", existing == null ? "" : existing.optString("title"));
              Ui.field(p, "MEAL", title);
              EditText ingredients =
                  Ui.input(
                      a,
                      "One ingredient per line",
                      existing == null
                          ? ""
                          : MainActivity.join(Engine.array(existing, "ingredients"), "\n"));
              ingredients.setSingleLine(false);
              ingredients.setMinLines(3);
              Ui.field(p, "INGREDIENTS", ingredients);
              EditText notes =
                  Ui.input(
                      a,
                      "Optional preparation notes",
                      existing == null ? "" : existing.optString("notes"));
              notes.setSingleLine(false);
              notes.setMinLines(2);
              Ui.field(p, "PREPARATION NOTES · OPTIONAL", notes);
              EditText minutes =
                  Ui.input(
                      a,
                      "Minutes",
                      existing == null ? "30" : String.valueOf(existing.optInt("minutes", 30)));
              minutes.setInputType(InputType.TYPE_CLASS_NUMBER);
              Ui.field(p, "COOKING MINUTES", minutes);
              final boolean[] treat = {existing != null && existing.optBoolean("treat")};
              Ui.toggle(p, "This is a treat meal", treat[0], v -> treat[0] = v);
              p.addView(
                  Ui.button(
                      a,
                      "Save meal",
                      true,
                      () -> {
                        try {
                          int time = Integer.parseInt(minutes.getText().toString());
                          if (time < 0 || time > 1440)
                            throw new IllegalArgumentException("Use a valid cooking time.");
                          JSONObject m =
                              Engine.obj(
                                  "id",
                                  existing == null ? Engine.id() : existing.optString("id"),
                                  "title",
                                  title.getText().toString().trim(),
                                  "ingredients",
                                  Meals.parts(ingredients.getText().toString()),
                                  "minutes",
                                  time,
                                  "notes",
                                  notes.getText().toString().trim(),
                                  "source",
                                  "Your meal",
                                  "treat",
                                  treat[0],
                                  "eaten",
                                  existing != null && existing.optBoolean("eaten"));
                          Meals.validateMeal(m);
                          dialog[0].dismiss();
                          PlannerUi.change(a, d -> Meals.save(d, date, slot, m));
                          open(a, date);
                        } catch (Exception e) {
                          Ui.toast(
                              a,
                              e instanceof NumberFormatException
                                  ? "Enter cooking minutes."
                                  : e.getMessage());
                        }
                      }));
            });
  }

  static void schedule(MainActivity a, LocalDate date, String slot) {
    if (Store.read(a).optInt("scheduleVersion") >= 1) {
      ScheduleUi.editDay(a, date, false);
      Ui.toast(
          a,
          "Edit the meal slot here, or add an activity with its meal type. Save changes when"
              + " ready.");
      return;
    }
    JSONObject m = Meals.saved(Store.read(a), date, slot);
    if (m == null) return;
    final Dialog[] dialog = new Dialog[1];
    final int[] start = {slot.equals("Breakfast") ? 480 : slot.equals("Lunch") ? 780 : 1200};
    JSONObject old = Engine.findTask(Store.read(a), date.toString(), m.optString("activityId"));
    if (old != null) start[0] = old.optInt("start");
    dialog[0] =
        Ui.sheet(
            a,
            "Choose a meal time",
            p -> {
              TextView time = Ui.button(a, Engine.time(start[0]), false, () -> {});
              time.setOnClickListener(
                  v ->
                      a.pickTime(
                          start[0],
                          x -> {
                            start[0] = x;
                            time.setText(Engine.time(x));
                          }));
              Ui.field(p, "START", time);
              EditText length = Ui.input(a, "Minutes", "30");
              length.setInputType(InputType.TYPE_CLASS_NUMBER);
              Ui.field(p, "TIME TO EAT", length);
              p.addView(
                  Ui.button(
                      a,
                      "Add to timetable",
                      true,
                      () -> {
                        try {
                          int minutes = Integer.parseInt(length.getText().toString());
                          JSONObject candidate =
                              Engine.task(
                                  slot + " · " + m.optString("title"), start[0], minutes, false);
                          if (old != null) Engine.put(candidate, "id", old.optString("id"));
                          Engine.validateTask(candidate);
                          Runnable apply =
                              () -> {
                                dialog[0].dismiss();
                                PlannerUi.change(
                                    a, d -> Meals.addToPlan(d, date, slot, start[0], minutes));
                                Ui.toast(a, "Meal time saved in Plan");
                              };
                          String warning = Planner.activityWarning(Store.read(a), date, candidate);
                          if (warning.isEmpty()) apply.run();
                          else Ui.confirm(a, "Check your plan", warning, apply);
                        } catch (Exception e) {
                          Ui.toast(
                              a,
                              e instanceof NumberFormatException
                                  ? "Enter a duration."
                                  : e.getMessage());
                        }
                      }));
            });
  }

  static void shopping(MainActivity a, LocalDate date) {
    Ui.sheet(
        a,
        "Shopping · " + date + " onwards",
        p -> {
          Map<String, Integer> list = Meals.shopping(Store.read(a), date, 7);
          if (list.isEmpty())
            p.addView(Ui.text(a, "Save some meals first. Eaten meals are excluded.", 14, Ui.MUTED));
          p.addView(
              Ui.text(
                  a,
                  "Ingredient checklist for seven days. Counts show meals using it, not quantities"
                      + " to buy.",
                  13,
                  Ui.MUTED));
          JSONObject checked =
              Engine.object(Engine.object(Store.read(a), "shoppingChecks"), date.toString());
          for (Map.Entry<String, Integer> e : list.entrySet()) {
            CheckBox c = new CheckBox(a);
            c.setText(e.getKey() + " · " + e.getValue() + " meal" + (e.getValue() == 1 ? "" : "s"));
            c.setTextColor(Ui.TEXT);
            c.setMinHeight(Ui.dp(a, 50));
            c.setChecked(checked.optBoolean(e.getKey()));
            c.setOnClickListener(
                v ->
                    PlannerUi.change(
                        a,
                        d ->
                            Engine.put(
                                Engine.object(Engine.object(d, "shoppingChecks"), date.toString()),
                                e.getKey(),
                                c.isChecked())));
            p.addView(c);
          }
          p.addView(
              Ui.action(
                  a,
                  "Copy shopping list",
                  () -> {
                    StringBuilder s = new StringBuilder();
                    for (Map.Entry<String, Integer> e : list.entrySet())
                      s.append(e.getKey()).append(" · ").append(e.getValue()).append(" meals\n");
                    copy(a, s.toString());
                    Ui.toast(a, "Shopping list copied");
                  }));
        });
  }

  static void copy(MainActivity a, String text) {
    a.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("FORGE", text));
  }

  static void ai(MainActivity a, LocalDate date) {
    Ui.sheet(
        a,
        "AI meal ideas",
        p -> {
          p.addView(Ui.bold(a, "A plan you can review.", 22, Ui.TEXT));
          p.addView(
              Ui.text(
                  a,
                  "Generate breakfast, lunch and dinner ideas with Gemini. Nothing changes until"
                      + " you review and save the result.",
                  14,
                  Ui.MUTED));
          Ui.space(p, 16);
          Spinner days = Ui.select(p, "PLAN LENGTH", new String[] {"One day", "Seven days"}, 0);
          p.addView(
              Ui.text(
                  a,
                  "Uses your food choice, cuisine, budget style, cooking time and plan dates. Your"
                      + " name, health details, ingredient exclusions, tasks and saved history are"
                      + " not sent. Exclusions are checked locally; review all ingredients"
                      + " yourself.",
                  12,
                  Ui.MUTED));
          Ui.space(p, 12);
          p.addView(
              Ui.text(
                  a,
                  "Internet and Google app verification are required. Free usage has limits, and"
                      + " Google may use prompts and responses to improve its products.",
                  12,
                  Ui.MUTED));
          TextView generate =
              Ui.button(
                  a,
                  "Generate with AI",
                  true,
                  () -> {
                    if (MealAi.running(a)) {
                      Ui.toast(a, "A meal request is already running.");
                      return;
                    }
                    JSONObject prefs = Engine.copy(Meals.preferences(Store.read(a)));
                    int count = days.getSelectedItemPosition() == 0 ? 1 : 7;
                    AlertDialog progress =
                        new AlertDialog.Builder(a)
                            .setTitle("Creating meal ideas…")
                            .setMessage(
                                "This may take a moment. You can cancel without changing your saved"
                                    + " meals.")
                            .setNegativeButton("Cancel", (d, w) -> MealAi.cancel(a))
                            .create();
                    progress.setOnCancelListener(d -> MealAi.cancel(a));
                    progress.setOnDismissListener(d -> MealAi.cancel(a));
                    progress.show();
                    MealAi.generate(
                        a,
                        prefs,
                        date,
                        count,
                        progress::dismiss,
                        draft -> {
                          Ui.closeDialogs(a);
                          preview(a, draft, date);
                        },
                        message ->
                            new AlertDialog.Builder(a)
                                .setTitle("AI meal ideas unavailable")
                                .setMessage(message)
                                .setPositiveButton(
                                    "Offline suggestions", (d, w) -> draft(a, date, count))
                                .setNegativeButton("Close", null)
                                .show());
                  });
          generate.setTag("generate_ai_meals");
          p.addView(generate);
          p.addView(Ui.action(a, "Food preferences", () -> preferences(a, date)));
          p.addView(
              Ui.action(
                  a,
                  "Use offline suggestions",
                  () -> draft(a, date, days.getSelectedItemPosition() == 0 ? 1 : 7)));
          p.addView(Ui.action(a, "Browser copy / paste alternative", () -> manualAi(a, date)));
        });
  }

  static void manualAi(MainActivity a, LocalDate date) {
    Ui.sheet(
        a,
        "AI meal ideas · optional",
        p -> {
          p.addView(Ui.bold(a, "Use your free AI account", 21, Ui.TEXT));
          p.addView(
              Ui.text(
                  a,
                  "As an alternative to in-app generation, copy a structured request, use Gemini in"
                      + " your browser, and paste its JSON answer below. Your Gemini account’s"
                      + " availability and limits apply.",
                  14,
                  Ui.MUTED));
          p.addView(
              Ui.text(
                  a,
                  "The request includes only generic cuisine, food choice, budget style and cooking"
                      + " time. Names, health details, exclusions and your timetable are not"
                      + " included. Review every meal and ingredient before saving.",
                  12,
                  Ui.MUTED));
          Spinner days = Ui.select(p, "PLAN LENGTH", new String[] {"One day", "Seven days"}, 0);
          p.addView(
              Ui.button(
                  a,
                  "Copy request & open Gemini",
                  true,
                  () -> {
                    copy(
                        a,
                        Meals.aiRequest(
                            Meals.preferences(Store.read(a)),
                            date,
                            days.getSelectedItemPosition() == 0 ? 1 : 7));
                    try {
                      a.startActivity(
                          new Intent(Intent.ACTION_VIEW, Uri.parse("https://gemini.google.com/")));
                    } catch (ActivityNotFoundException e) {
                      Ui.toast(a, "Request copied. Open your preferred AI app.");
                    }
                  }));
          EditText json = Ui.input(a, "Paste the JSON response here", "");
          json.setSingleLine(false);
          json.setMinLines(5);
          Ui.field(p, "AI RESPONSE", json);
          p.addView(
              Ui.button(
                  a,
                  "Validate & preview",
                  false,
                  () -> {
                    try {
                      JSONArray imported =
                          Meals.parseAi(
                              json.getText().toString(),
                              Meals.preferences(Store.read(a)),
                              date,
                              days.getSelectedItemPosition() == 0 ? 1 : 7);
                      preview(a, imported, date);
                    } catch (Exception e) {
                      Ui.toast(
                          a,
                          e.getMessage() == null
                              ? "Could not read the response. Ask for the requested JSON format."
                              : e.getMessage());
                    }
                  }));
          p.addView(
              Ui.action(
                  a,
                  "Use offline suggestions instead",
                  () -> draft(a, date, days.getSelectedItemPosition() == 0 ? 1 : 7)));
        });
  }
}
