package com.joel.forge;

import static org.junit.Assert.*;

import java.time.*;
import java.util.*;
import org.json.*;
import org.junit.Test;

public class MealsTest {
  private final LocalDate date = LocalDate.of(2026, 12, 4);

  @Test
  public void weeklyDraftHasAllMealsWithoutSaving() {
    JSONObject d = Engine.defaults();
    JSONArray draft = Meals.draft(d, date, 7);
    assertEquals(7, draft.length());
    for (int i = 0; i < 7; i++)
      for (String slot : Meals.SLOTS) assertNotNull(draft.optJSONObject(i).optJSONObject(slot));
    assertNull(Meals.saved(d, date, "Breakfast"));
  }

  @Test
  public void preferenceFiltersDietBudgetTimeAndExclusions() {
    JSONObject p = Engine.obj("diet", 0, "budget", 1, "maxMinutes", 30, "exclude", "milk, peanuts");
    for (String slot : Meals.SLOTS)
      for (JSONObject m : Meals.suggestions(p, slot, date, Set.of())) {
        assertEquals(0, m.optInt("diet"));
        assertTrue(m.optInt("minutes") <= 30);
        assertEquals(1, m.optInt("budget"));
        assertFalse(m.optJSONArray("allergens").toString().contains("milk"));
        assertFalse(m.optJSONArray("allergens").toString().contains("peanuts"));
      }
  }

  @Test
  public void pantryIngredientsAffectRanking() {
    JSONObject p = Engine.obj("pantry", "oats", "cuisine", "Kerala");
    assertTrue(
        Meals.suggestions(p, "Breakfast", date, Set.of())
            .get(0)
            .optString("title")
            .contains("Oats"));
  }

  @Test
  public void saveDoesNotOverwriteExistingMealsByDefault() {
    JSONObject d = Engine.defaults();
    Meals.save(
        d,
        date,
        "Breakfast",
        Engine.obj(
            "id", "mine", "title", "My breakfast", "ingredients", new JSONArray().put("rice")));
    Meals.saveDraft(d, Meals.draft(d, date, 1), false);
    assertEquals("My breakfast", Meals.saved(d, date, "Breakfast").optString("title"));
    assertNotNull(Meals.saved(d, date, "Lunch"));
  }

  @Test
  public void replacingPlanKeepsEatenMeals() {
    JSONObject d = Engine.defaults();
    Meals.saveDraft(d, Meals.draft(d, date, 1), false);
    JSONObject b = Meals.saved(d, date, "Breakfast");
    Engine.put(b, "title", "Already eaten");
    Engine.put(b, "eaten", true);
    Meals.saveDraft(d, Meals.draft(d, date, 1), true);
    assertEquals("Already eaten", Meals.saved(d, date, "Breakfast").optString("title"));
  }

  @Test
  public void savingMealsDoesNotScheduleEatingTimes() {
    JSONObject d = Engine.defaults();
    Meals.saveDraft(d, Meals.draft(d, date, 1), false);
    assertTrue(Engine.tasks(d, date).isEmpty());
  }

  @Test
  public void addingMealTimeTwiceUpdatesSameActivity() {
    JSONObject d = Engine.defaults();
    Meals.saveDraft(d, Meals.draft(d, date, 1), false);
    Meals.addToPlan(d, date, "Breakfast", 480, 30);
    Meals.addToPlan(d, date, "Breakfast", 500, 20);
    assertEquals(1, Engine.tasks(d, date).size());
    assertEquals(500, Engine.tasks(d, date).get(0).optInt("start"));
  }

  @Test
  public void swappingUpdatesLinkedActivity() {
    JSONObject d = Engine.defaults();
    Meals.saveDraft(d, Meals.draft(d, date, 1), false);
    Meals.addToPlan(d, date, "Breakfast", 480, 30);
    JSONObject m = Engine.copy(Meals.saved(d, date, "Breakfast"));
    Engine.put(m, "title", "New meal");
    Meals.save(d, date, "Breakfast", m);
    assertEquals("Breakfast · New meal", Engine.tasks(d, date).get(0).optString("title"));
  }

  @Test
  public void shoppingCountsIngredientsAndSkipsEatenMeals() {
    JSONObject d = Engine.defaults();
    JSONObject meal =
        Engine.obj("title", "Lunch", "ingredients", new JSONArray().put("rice").put("lentils"));
    Meals.save(d, date, "Lunch", meal);
    Meals.save(d, date.plusDays(1), "Lunch", meal);
    assertEquals(Integer.valueOf(2), Meals.shopping(d, date, 7).get("rice"));
    Engine.put(Meals.saved(d, date, "Lunch"), "eaten", true);
    assertEquals(Integer.valueOf(1), Meals.shopping(d, date, 7).get("rice"));
  }

  @Test
  public void treatLoggingHappensOnce() {
    JSONObject d = Engine.defaults();
    Meals.save(
        d,
        date,
        "Dinner",
        Engine.obj("title", "Treat", "ingredients", new JSONArray().put("rice"), "treat", true));
    Meals.eaten(d, date, "Dinner", 1);
    Meals.eaten(d, date, "Dinner", 2);
    assertEquals(1, Engine.ruleCount(d, Meals.treatRule(d), date));
  }

  private String response(String ingredient) {
    JSONObject day = Engine.obj("date", date.toString());
    for (String slot : Meals.SLOTS)
      Engine.put(
          day,
          slot,
          Engine.obj(
              "title",
              "Vegetable meal",
              "minutes",
              20,
              "ingredients",
              new JSONArray().put(ingredient)));
    return Engine.obj("days", new JSONArray().put(day)).toString();
  }

  @Test
  public void validAiJsonPreviewsWithoutSaving() {
    JSONArray draft =
        Meals.parseAi("```json\n" + response("rice") + "\n```", new JSONObject(), date, 1);
    assertEquals(1, draft.length());
    assertEquals(
        "AI import · reviewed by you",
        draft.optJSONObject(0).optJSONObject("Lunch").optString("source"));
  }

  @Test(expected = IllegalArgumentException.class)
  public void aiCannotIgnoreIngredientExclusions() {
    Meals.parseAi(response("peanuts"), Engine.obj("exclude", "peanuts"), date, 1);
  }

  @Test(expected = IllegalArgumentException.class)
  public void vegetarianAiResponseRejectsMeat() {
    Meals.parseAi(response("chicken"), Engine.obj("diet", 0), date, 1);
  }

  @Test(expected = IllegalArgumentException.class)
  public void wrongAiDatesAreRejected() {
    Meals.parseAi(response("rice"), new JSONObject(), date.plusDays(1), 1);
  }

  @Test
  public void aiPromptDoesNotSendExclusionsOrPersonalDetails() {
    JSONObject p = Engine.obj("exclude", "private-allergy", "name", "Joel", "pantry", "my-pantry");
    String request = Meals.aiRequest(p, date, 1);
    assertFalse(request.contains("private-allergy"));
    assertFalse(request.contains("Joel"));
    assertFalse(request.contains("my-pantry"));
  }
}
