package com.joel.forge;

import java.time.*;
import java.util.*;
import org.json.*;

/** Local meal ideas, without calorie prescriptions or generated nutrition claims. */
final class Meals {
  static final String[] SLOTS = {"Breakfast", "Lunch", "Dinner"};
  // Slot | meal | dietary level (0 vegetarian, 1 egg, 2 meat/fish) | cuisine | cooking minutes |
  // budget level | ingredients | allergens
  private static final String DATA =
      """
Breakfast|Puttu, kadala curry & banana|0|Kerala|30|1|rice flour,chickpeas,coconut,banana,onion,tomato|coconut
Breakfast|Idli, sambar & chutney|0|Kerala|25|1|idli batter,lentils,mixed vegetables,coconut|coconut
Breakfast|Dosa, sambar & tomato chutney|0|Kerala|25|1|dosa batter,lentils,mixed vegetables,tomato|
Breakfast|Appam & vegetable stew|0|Kerala|30|1|appam batter,mixed vegetables,coconut milk|coconut
Breakfast|Idiyappam & green gram curry|0|Kerala|30|1|rice flour,green gram,coconut,onion|coconut
Breakfast|Vegetable upma & curd|0|Indian|20|1|semolina,mixed vegetables,curd|wheat,gluten,milk
Breakfast|Oats, milk, banana & peanuts|0|Mixed|10|1|oats,milk,banana,peanuts|milk,peanuts,nuts
Breakfast|Vegetable poha & peanuts|0|Indian|20|1|flattened rice,mixed vegetables,peanuts|peanuts,nuts
Breakfast|Whole-wheat toast, paneer & fruit|0|Mixed|15|2|whole-wheat bread,paneer,tomato,seasonal fruit|wheat,gluten,milk
Breakfast|Chapati, egg bhurji & cucumber|1|Indian|20|1|whole-wheat flour,egg,onion,tomato,cucumber|wheat,gluten,egg
Breakfast|Dosa, boiled eggs & tomato chutney|1|Kerala|20|1|dosa batter,egg,tomato|egg
Breakfast|Toast, omelette & banana|1|Mixed|15|1|whole-wheat bread,egg,onion,banana|wheat,gluten,egg
Lunch|Rice, sambar, beans thoran & curd|0|Kerala|35|1|rice,lentils,mixed vegetables,beans,coconut,curd|coconut,milk
Lunch|Rice, green gram curry & cabbage thoran|0|Kerala|30|1|rice,green gram,cabbage,coconut,onion|coconut
Lunch|Matta rice, kadala curry & cucumber|0|Kerala|35|1|matta rice,chickpeas,onion,tomato,cucumber|
Lunch|Chapati, dal & mixed vegetables|0|Indian|30|1|whole-wheat flour,lentils,mixed vegetables|wheat,gluten
Lunch|Vegetable khichdi & curd|0|Indian|30|1|rice,lentils,mixed vegetables,curd|milk
Lunch|Chickpea rice bowl & cucumber salad|0|Mixed|25|1|rice,chickpeas,cucumber,tomato,lemon|
Lunch|Vegetable pulao, rajma & salad|0|Indian|35|1|rice,kidney beans,mixed vegetables,cucumber|
Lunch|Paneer wrap & carrot salad|0|Mixed|25|2|whole-wheat flour,paneer,capsicum,carrot|wheat,gluten,milk
Lunch|Rice, egg curry & spinach thoran|1|Kerala|30|1|rice,egg,spinach,coconut,onion,tomato|egg,coconut
Lunch|Rice, fish curry & beans thoran|2|Kerala|35|2|rice,fish,beans,coconut,tomato|fish,coconut
Lunch|Chapati, chicken curry & cucumber|2|Indian|35|2|whole-wheat flour,chicken,onion,tomato,cucumber|wheat,gluten
Lunch|Chicken rice bowl & vegetables|2|Mixed|30|2|rice,chicken,mixed vegetables,lemon|
Dinner|Chapati, green gram curry & salad|0|Kerala|25|1|whole-wheat flour,green gram,cucumber,tomato|wheat,gluten
Dinner|Dosa, sambar & carrot salad|0|Kerala|25|1|dosa batter,lentils,mixed vegetables,carrot|
Dinner|Idiyappam & vegetable kurma|0|Kerala|30|1|rice flour,mixed vegetables,coconut|coconut
Dinner|Rice, dal & stir-fried vegetables|0|Indian|30|1|rice,lentils,mixed vegetables|
Dinner|Vegetable-lentil soup & toast|0|Mixed|25|1|lentils,mixed vegetables,whole-wheat bread|wheat,gluten
Dinner|Chickpea chapati roll & cucumber|0|Indian|25|1|whole-wheat flour,chickpeas,onion,cucumber|wheat,gluten
Dinner|Paneer bhurji, chapati & salad|0|Indian|25|2|paneer,whole-wheat flour,onion,tomato,cucumber|wheat,gluten,milk
Dinner|Vegetable oats & curd|0|Mixed|15|1|oats,mixed vegetables,curd|milk
Dinner|Appam & egg curry|1|Kerala|25|1|appam batter,egg,onion,tomato|egg
Dinner|Egg fried rice with vegetables|1|Mixed|25|1|rice,egg,mixed vegetables|egg
Dinner|Grilled fish, rice & vegetables|2|Kerala|30|2|fish,rice,mixed vegetables,lemon|fish
Dinner|Chicken vegetable soup & chapati|2|Mixed|35|2|chicken,mixed vegetables,whole-wheat flour|wheat,gluten
""";

  static List<JSONObject> catalog() {
    List<JSONObject> out = new ArrayList<>();
    int n = 0;
    for (String line : DATA.trim().split("\\n")) {
      String[] v = line.split("\\|", -1);
      out.add(
          Engine.obj(
              "id",
              "meal-" + (n++),
              "slot",
              v[0],
              "title",
              v[1],
              "diet",
              Integer.parseInt(v[2]),
              "cuisine",
              v[3],
              "minutes",
              Integer.parseInt(v[4]),
              "budget",
              Integer.parseInt(v[5]),
              "ingredients",
              parts(v[6]),
              "allergens",
              parts(v[7]),
              "source",
              "Offline collection",
              "eaten",
              false,
              "treat",
              false));
    }
    return out;
  }

  static JSONArray parts(String text) {
    JSONArray a = new JSONArray();
    for (String s : text.toLowerCase(Locale.ROOT).split("[,\\n]")) {
      String v = s.trim();
      if (!v.isEmpty()) a.put(v);
    }
    return a;
  }

  static JSONObject preferences(JSONObject d) {
    return Engine.object(d, "mealPreferences");
  }

  static JSONObject saved(JSONObject d, LocalDate date, String slot) {
    return Engine.object(Engine.object(d, "mealPlans"), date.toString()).optJSONObject(slot);
  }

  static List<JSONObject> suggestions(
      JSONObject prefs, String slot, LocalDate date, Set<String> except) {
    List<JSONObject> out = new ArrayList<>();
    for (JSONObject m : catalog()) {
      if (!slot.equals(m.optString("slot"))
          || m.optInt("diet") > prefs.optInt("diet", 0)
          || m.optInt("minutes") > prefs.optInt("maxMinutes", 40)
          || m.optInt("budget") > prefs.optInt("budget", 2)
          || except.contains(m.optString("id"))) continue;
      String hay =
          (m.optJSONArray("ingredients").toString() + "," + m.optJSONArray("allergens").toString())
              .toLowerCase(Locale.ROOT);
      boolean excluded = false;
      JSONArray banned = parts(prefs.optString("exclude"));
      for (int i = 0; i < banned.length(); i++)
        if (hay.contains(banned.optString(i))) excluded = true;
      if (!excluded) out.add(Engine.copy(m));
    }
    List<String> pantry = new ArrayList<>();
    JSONArray pa = parts(prefs.optString("pantry"));
    for (int i = 0; i < pa.length(); i++) pantry.add(pa.optString(i));
    out.sort(
        Comparator.<JSONObject>comparingInt(m -> score(m, prefs, pantry))
            .reversed()
            .thenComparingInt(m -> Math.floorMod((m.optString("id") + date).hashCode(), 997)));
    return out;
  }

  private static int score(JSONObject m, JSONObject p, List<String> pantry) {
    int score = m.optString("cuisine").equals(p.optString("cuisine", "Kerala")) ? 2 : 0;
    String ingredients = m.optJSONArray("ingredients").toString();
    for (String s : pantry) if (ingredients.contains(s)) score += 3;
    return score;
  }

  static JSONArray draft(JSONObject d, LocalDate from, int days) {
    JSONArray out = new JSONArray();
    JSONObject prefs = preferences(d);
    Map<String, Set<String>> used = new HashMap<>();
    for (String slot : SLOTS) used.put(slot, new HashSet<>());
    for (int i = 0; i < days; i++) {
      LocalDate date = from.plusDays(i);
      JSONObject day = Engine.obj("date", date.toString());
      for (String slot : SLOTS) {
        List<JSONObject> choices = suggestions(prefs, slot, date, used.get(slot));
        if (choices.isEmpty()) choices = suggestions(prefs, slot, date, Collections.emptySet());
        if (choices.isEmpty())
          throw new IllegalArgumentException(
              "No "
                  + slot.toLowerCase(Locale.ROOT)
                  + " ideas match these preferences. Increase cooking time or budget, or enter a"
                  + " meal manually. Keep ingredient exclusions that you need.");
        JSONObject m = choices.get(0);
        used.get(slot).add(m.optString("id"));
        Engine.put(day, slot, m);
      }
      out.put(day);
    }
    return out;
  }

  static void saveDraft(JSONObject d, JSONArray draft, boolean replace) {
    for (int i = 0; i < draft.length(); i++) {
      JSONObject day = draft.optJSONObject(i);
      LocalDate date = LocalDate.parse(day.optString("date"));
      for (String slot : SLOTS) {
        JSONObject old = saved(d, date, slot);
        if (old == null || replace) {
          if (old != null && old.optBoolean("eaten")) continue;
          save(d, date, slot, day.optJSONObject(slot));
        }
      }
    }
  }

  static void validateMeal(JSONObject meal) {
    if (meal == null
        || meal.optString("title").trim().isEmpty()
        || meal.optString("title").length() > 160)
      throw new IllegalArgumentException("Enter a meal name up to 160 characters.");
    if (meal.optString("notes").length() > 2000)
      throw new IllegalArgumentException("Keep preparation notes under 2000 characters.");
    if (meal.optJSONArray("ingredients") == null || meal.optJSONArray("ingredients").length() > 40)
      throw new IllegalArgumentException("Invalid ingredient list.");
    JSONArray ingredients = meal.optJSONArray("ingredients");
    for (int i = 0; i < ingredients.length(); i++)
      if (!(ingredients.opt(i) instanceof String) || ingredients.optString(i).length() > 100)
        throw new IllegalArgumentException("Invalid ingredient name.");
    if (meal.optInt("minutes", 30) < 0 || meal.optInt("minutes", 30) > 1440)
      throw new IllegalArgumentException("Invalid cooking time.");
  }

  static void save(JSONObject d, LocalDate date, String slot, JSONObject meal) {
    validateMeal(meal);
    if (!Arrays.asList(SLOTS).contains(slot))
      throw new IllegalArgumentException("Invalid meal slot.");
    JSONObject old = saved(d, date, slot);
    JSONObject copy = Engine.copy(meal);
    if (old != null) {
      for (String key : new String[] {"activityId", "treatLogged", "treatRuleId"})
        if (old.has(key)) Engine.put(copy, key, old.opt(key));
    }
    Engine.put(Engine.object(Engine.object(d, "mealPlans"), date.toString()), slot, copy);
    JSONObject b =
        old == null ? null : Engine.findTask(d, date.toString(), old.optString("activityId"));
    if (b != null && Engine.actionable(b))
      Engine.put(b, "title", slot + " · " + copy.optString("title"));
  }

  static void addToPlan(JSONObject d, LocalDate date, String slot, int start, int duration) {
    JSONObject m = saved(d, date, slot);
    if (m == null) throw new IllegalArgumentException("Save a meal first.");
    JSONObject old = Engine.findTask(d, date.toString(), m.optString("activityId"));
    if (old == null)
      for (JSONObject b : Engine.tasks(d, date))
        if (slot.equals(Schedules.slot(b))) {
          old = b;
          break;
        }
    JSONObject t =
        old == null
            ? Engine.task(slot + " · " + m.optString("title"), start, duration, false)
            : Engine.copy(old);
    if (old != null && !Engine.actionable(old))
      throw new IllegalArgumentException("This meal activity is already completed.");
    Engine.put(t, "start", start);
    Engine.put(t, "duration", duration);
    Engine.put(t, "mealSlot", slot);
    Engine.validateTask(t);
    JSONArray a = Engine.array(Engine.day(d, date), "tasks");
    if (old == null) a.put(t);
    else
      for (int i = 0; i < a.length(); i++)
        if (a.optJSONObject(i).optString("id").equals(t.optString("id"))) {
          try {
            a.put(i, t);
          } catch (JSONException e) {
            throw new IllegalStateException(e);
          }
        }
    Engine.put(m, "activityId", t.optString("id"));
    if (d.optInt("scheduleVersion") >= 1) Engine.put(Engine.day(d, date), "dayEdited", true);
  }

  static Map<String, Integer> shopping(JSONObject d, LocalDate from, int days) {
    Map<String, Integer> out = new TreeMap<>();
    for (int i = 0; i < days; i++)
      for (String slot : SLOTS) {
        JSONObject m = saved(d, from.plusDays(i), slot);
        if (m == null || m.optBoolean("eaten")) continue;
        JSONArray ingredients = Engine.array(m, "ingredients");
        for (int j = 0; j < ingredients.length(); j++) {
          String s = ingredients.optString(j).trim();
          if (!s.isEmpty()) out.put(s, out.getOrDefault(s, 0) + 1);
        }
      }
    return out;
  }

  static JSONObject treatRule(JSONObject d) {
    for (int i = 0; i < Engine.array(d, "rules").length(); i++) {
      JSONObject r = Engine.array(d, "rules").optJSONObject(i);
      if (r != null
          && "limit".equals(r.optString("kind"))
          && (r.optString("name").toLowerCase(Locale.ROOT).contains("treat")
              || r.optString("name").toLowerCase(Locale.ROOT).contains("junk"))) return r;
    }
    return null;
  }

  static void eaten(JSONObject d, LocalDate date, String slot, long now) {
    JSONObject m = saved(d, date, slot);
    if (m == null || m.optBoolean("eaten")) return;
    Engine.put(m, "eaten", true);
    if (m.optBoolean("treat") && !m.optBoolean("treatLogged")) {
      JSONObject r = treatRule(d);
      if (r != null) {
        Engine.logRule(d, r.optString("id"), date);
        Engine.put(m, "treatLogged", true);
        Engine.put(m, "treatRuleId", r.optString("id"));
      }
    }
    Engine.history(d, "Meal logged: " + m.optString("title"), now);
  }

  static String aiRequest(JSONObject prefs, LocalDate from, int days) {
    return "Suggest general meal ideas (not a medical diet) for "
        + days
        + " days starting "
        + from
        + ". Cuisine: "
        + prefs.optString("cuisine", "Kerala")
        + ". Food choice: "
        + new String[] {
              "vegetarian (no eggs, meat or fish)",
              "vegetarian plus eggs (no meat or fish)",
              "may include eggs, meat or fish"
            }
            [Math.max(0, Math.min(2, prefs.optInt("diet")))]
        + ". Budget style: "
        + (prefs.optInt("budget", 2) == 1 ? "economy ingredients" : "flexible")
        + ". Maximum cooking time per meal: "
        + prefs.optInt("maxMinutes", 40)
        + " minutes. Avoid calorie prescriptions. Return only JSON with exactly this structure:"
        + " {\"days\":[{\"date\":\""
        + from
        + "\",\"Breakfast\":{\"title\":\"meal"
        + " name\",\"ingredients\":[\"ingredient\"],\"minutes\":20},\"Lunch\":{\"title\":\"meal"
        + " name\",\"ingredients\":[\"ingredient\"],\"minutes\":30},\"Dinner\":{\"title\":\"meal"
        + " name\",\"ingredients\":[\"ingredient\"],\"minutes\":25}}]}. Use all requested dates,"
        + " one entry per date, ingredient names without quantities, no links or markdown.";
  }

  static JSONArray parseAi(String raw, JSONObject prefs, LocalDate from, int days) {
    if (raw.length() > 100000) throw new IllegalArgumentException("Response too long.");
    String text = raw.trim();
    if (text.startsWith("```")) {
      int line = text.indexOf('\n');
      if (line >= 0) text = text.substring(line + 1);
      if (text.endsWith("```")) text = text.substring(0, text.length() - 3).trim();
    }
    try {
      JSONArray input = new JSONObject(text).getJSONArray("days");
      if (input.length() != days)
        throw new IllegalArgumentException("The response must include exactly " + days + " days.");
      JSONArray result = new JSONArray();
      Set<String> seen = new HashSet<>();
      for (int i = 0; i < input.length(); i++) {
        JSONObject day = input.getJSONObject(i);
        LocalDate date = LocalDate.parse(day.getString("date"));
        if (date.isBefore(from)
            || !date.isBefore(from.plusDays(days))
            || !seen.add(date.toString()))
          throw new IllegalArgumentException("Response dates do not match the requested days.");
        JSONObject clean = Engine.obj("date", date.toString());
        for (String slot : SLOTS) {
          JSONObject m = day.getJSONObject(slot);
          validateMeal(m);
          JSONArray ingredients = m.getJSONArray("ingredients");
          if (ingredients.length() < 1 || ingredients.length() > 40)
            throw new IllegalArgumentException("Use 1–40 ingredients per meal.");
          StringBuilder hay = new StringBuilder(m.optString("title").toLowerCase(Locale.ROOT));
          JSONArray normalized = new JSONArray();
          for (int j = 0; j < ingredients.length(); j++) {
            if (!(ingredients.opt(j) instanceof String) || ingredients.getString(j).length() > 100)
              throw new IllegalArgumentException("Invalid ingredient.");
            String ingredient = ingredients.getString(j).toLowerCase(Locale.ROOT).trim();
            if (ingredient.isEmpty()) throw new IllegalArgumentException("Empty ingredient.");
            normalized.put(ingredient);
            hay.append(',').append(ingredient);
          }
          JSONArray banned = parts(prefs.optString("exclude"));
          for (int j = 0; j < banned.length(); j++)
            if (hay.toString().contains(banned.optString(j)))
              throw new IllegalArgumentException(
                  "AI response contains an excluded ingredient: " + banned.optString(j));
          int diet = prefs.optInt("diet", 0);
          String[] forbidden =
              diet == 0
                  ? new String[] {
                    "egg", "chicken", "fish", "beef", "pork", "mutton", "prawn", "shrimp", "meat"
                  }
                  : diet == 1
                      ? new String[] {
                        "chicken", "fish", "beef", "pork", "mutton", "prawn", "shrimp", "meat"
                      }
                      : new String[0];
          for (String word : forbidden)
            if (hay.toString().matches("(?s).*\\b" + word + "s?\\b.*"))
              throw new IllegalArgumentException(
                  "AI response conflicts with your food choice: " + word);
          int minutes = m.optInt("minutes", -1);
          if (minutes < 1 || minutes > prefs.optInt("maxMinutes", 40))
            throw new IllegalArgumentException("AI cooking time exceeds your limit.");
          Engine.put(
              clean,
              slot,
              Engine.obj(
                  "id",
                  Engine.id(),
                  "title",
                  m.optString("title").trim(),
                  "ingredients",
                  normalized,
                  "minutes",
                  minutes,
                  "source",
                  "AI import · reviewed by you",
                  "eaten",
                  false,
                  "treat",
                  false));
        }
        result.put(clean);
      }
      return result;
    } catch (JSONException e) {
      throw new IllegalArgumentException(
          "Paste valid JSON with days, dates, Breakfast, Lunch and Dinner.");
    }
  }
}
