package com.joel.forge;

import static org.junit.Assert.*;

import java.time.*;
import java.util.*;
import org.json.*;
import org.junit.Test;

public class SchedulesTest {
  @Test
  public void settingsChangesKeepOutingAndLowEnergyDayAdjustments() {
    JSONObject d = data();
    Schedules.saveTemplate(d, null, "Office", work(), new JSONObject(), 127);
    JSONObject day = Engine.day(d, future());
    Engine.put(day, "adjusted", true);
    Engine.put(Engine.tasks(d, future()).get(0), "duration", 5);
    Schedules.saveTemplate(d, "Office", "Office", new JSONArray(), new JSONObject(), 127);
    assertEquals(5, Engine.tasks(d, future()).get(0).optInt("duration"));
  }

  @Test
  public void deletedDayActivityKeepsLinkedTodoOnSameDateAsAnytime() {
    JSONObject d = data();
    Schedules.saveTemplate(d, null, "Office", work(), new JSONObject(), 127);
    JSONObject todo = Planner.todo("Send design", future().toString());
    Engine.put(todo, "blockId", Engine.tasks(d, future()).get(0).optString("id"));
    Planner.save(d, todo);
    String expected = Engine.array(Engine.day(d, future()), "tasks").toString();
    Schedules.saveDay(d, future(), new JSONArray(), expected);
    assertEquals(future().toString(), todo.optString("date"));
    assertEquals("", todo.optString("blockId"));
  }

  JSONObject data() {
    JSONObject d = Engine.defaults();
    Schedules.migrate(d);
    return d;
  }

  JSONArray work() {
    return new JSONArray().put(Engine.task("Design", 540, 60, false));
  }

  JSONObject settings(int start) {
    return Engine.obj("enabled", true, "start", start, "duration", 30, "reminder", true);
  }

  void breakfast(JSONObject d, int start) {
    JSONObject times = Engine.copy(Schedules.mealTimes(d));
    Engine.put(times, "Breakfast", settings(start));
    Schedules.saveMealTimes(d, times);
  }

  LocalDate future() {
    return LocalDate.now().plusDays(2);
  }

  @Test
  public void migrationRemovesOnlyUntouchedSamplesAndPreservesUserWork() {
    JSONObject d = Engine.defaults();
    JSONObject day = Engine.day(d, LocalDate.now());
    Engine.array(day, "tasks").put(Engine.task("My work", 600, 30, false));
    Engine.put(Engine.object(d, "routines"), "My routine", work());
    Engine.put(
        Engine.object(d, "routines").optJSONArray("Workday").optJSONObject(0),
        "title",
        "My morning");
    String before = Engine.array(day, "tasks").toString();
    Schedules.migrate(d);
    assertEquals(before, Engine.array(Engine.day(d, LocalDate.now()), "tasks").toString());
    assertTrue(Engine.object(d, "routines").has("My routine"));
    assertTrue(Engine.object(d, "routines").has("Workday"));
    assertEquals(0, Engine.object(d, "routines").optJSONArray("Holiday").length());
    assertTrue(Engine.day(d, LocalDate.now()).optBoolean("dayEdited"));
    String migrated = d.toString();
    Schedules.migrate(d);
    assertEquals(migrated, d.toString());
  }

  @Test
  public void newSchedulesHaveNoInventedActivitiesOrAssignedTimes() {
    JSONObject d = data();
    for (String n : Engine.keys(Engine.object(d, "routines")))
      assertEquals(0, Schedules.templateTasks(d, n).length());
    assertTrue(Engine.tasks(d, future()).isEmpty());
    for (String slot : Meals.SLOTS)
      assertFalse(Schedules.mealTimes(d).optJSONObject(slot).optBoolean("enabled"));
  }

  @Test
  public void assignmentUpdatesPreviouslyCachedEmptyDaysAndHasStableIds() {
    JSONObject d = data();
    LocalDate date = future();
    Engine.day(d, date);
    Schedules.saveTemplate(d, null, "Office", work(), new JSONObject(), 127);
    String id = Engine.tasks(d, date).get(0).optString("id");
    assertEquals("Office", Engine.day(d, date).optString("routine"));
    JSONObject readAgain = Engine.copy(d);
    assertEquals(id, Engine.tasks(readAgain, date).get(0).optString("id"));
    assertEquals(id, Engine.tasks(d, date.plusDays(1)).get(0).optString("id"));
  }

  @Test
  public void newWeeklyAssignmentReplacesOldOneOnlyOnChosenDays() {
    JSONObject d = data();
    Schedules.saveTemplate(d, null, "Office", work(), new JSONObject(), 31);
    Schedules.saveTemplate(d, null, "Rest", new JSONArray(), new JSONObject(), 96);
    Schedules.saveTemplate(d, "Rest", "Rest", new JSONArray(), new JSONObject(), 97);
    assertEquals("Rest", Engine.object(d, "weekSchedules").optString("1"));
    assertEquals("Office", Engine.object(d, "weekSchedules").optString("2"));
  }

  @Test
  public void renameRetainsActivityIdsAndWeeklyAssignments() {
    JSONObject d = data();
    JSONArray tasks = work();
    Schedules.saveTemplate(d, null, "Office", tasks, new JSONObject(), 127);
    String id = Engine.tasks(d, future()).get(0).optString("id");
    Schedules.saveTemplate(d, "Office", "College", tasks, new JSONObject(), 127);
    assertFalse(Engine.object(d, "routines").has("Office"));
    assertEquals("College", Engine.day(d, future()).optString("routine"));
    assertEquals(id, Engine.tasks(d, future()).get(0).optString("id"));
  }

  @Test
  public void editingOneDayDoesNotChangeTemplateAndSurvivesSettingsEdits() {
    JSONObject d = data();
    Schedules.saveTemplate(d, null, "Office", work(), new JSONObject(), 127);
    LocalDate date = future();
    JSONArray tasks = Schedules.copy(Engine.array(Engine.day(d, date), "tasks"));
    String expected = tasks.toString();
    Engine.put(tasks.optJSONObject(0), "start", 600);
    Schedules.saveDay(d, date, tasks, expected);
    assertEquals(
        540, Engine.object(d, "routines").optJSONArray("Office").optJSONObject(0).optInt("start"));
    JSONArray updated = work();
    Engine.put(updated.optJSONObject(0), "start", 660);
    Schedules.saveTemplate(d, "Office", "Office", updated, new JSONObject(), 127);
    assertEquals(600, Engine.tasks(d, date).get(0).optInt("start"));
    assertEquals(660, Engine.tasks(d, date.plusDays(1)).get(0).optInt("start"));
  }

  @Test
  public void manualSwitchDoesNotChangeWeeklyAssignmentOrToDos() {
    JSONObject d = data();
    Schedules.saveTemplate(d, null, "Office", work(), new JSONObject(), 127);
    Schedules.saveTemplate(d, "Holiday", "Holiday", new JSONArray(), new JSONObject(), 0);
    JSONObject todo = Planner.todo("Send file", future().toString());
    Planner.save(d, todo);
    Schedules.useForDay(d, future(), "Holiday");
    assertEquals("Holiday", Engine.day(d, future()).optString("routine"));
    assertTrue(Engine.tasks(d, future()).isEmpty());
    assertEquals("Office", Schedules.assigned(d, future()));
    assertNotNull(Planner.find(d, todo.optString("id")));
  }

  @Test
  public void deletingScheduleKeepsCompletedWorkAndDayOverrides() {
    JSONObject d = data();
    Schedules.saveTemplate(d, null, "Office", work(), new JSONObject(), 127);
    JSONObject t = Engine.tasks(d, future()).get(0);
    Engine.put(t, "status", "done");
    Schedules.deleteTemplate(d, "Office");
    assertEquals("done", Engine.tasks(d, future()).get(0).optString("status"));
    assertEquals("", Schedules.assigned(d, future()));
    assertTrue(Engine.tasks(d, future().plusDays(1)).isEmpty());
  }

  @Test
  public void linkedToDosAndFocusPreventActivityRemovalDuringTemplateRefresh() {
    JSONObject d = data();
    Schedules.saveTemplate(d, null, "Office", work(), new JSONObject(), 127);
    JSONObject t = Engine.tasks(d, future()).get(0),
        todo = Planner.todo("Specific job", future().toString());
    Engine.put(todo, "blockId", t.optString("id"));
    Planner.save(d, todo);
    Schedules.saveTemplate(d, "Office", "Office", new JSONArray(), new JSONObject(), 127);
    assertEquals(t.optString("id"), Engine.tasks(d, future()).get(0).optString("id"));
    assertEquals("Design", Planner.blockLabel(d, todo));
  }

  @Test
  public void mealDefaultsPreloadOnceAndCustomTimeWinsAfterGlobalChange() {
    JSONObject d = data();
    breakfast(d, 480);
    Schedules.saveTemplate(d, null, "Office", work(), new JSONObject(), 127);
    assertEquals(2, Engine.tasks(d, future()).size());
    JSONObject custom = Engine.task("Breakfast", 600, 20, false);
    Engine.put(custom, "mealSlot", "Breakfast");
    JSONArray tasks = work().put(custom);
    Schedules.saveTemplate(d, "Office", "Office", tasks, new JSONObject(), 127);
    breakfast(d, 510);
    assertEquals(
        1,
        Engine.tasks(d, future()).stream()
            .filter(t -> Schedules.slot(t).equals("Breakfast"))
            .count());
    assertEquals(
        600,
        Engine.tasks(d, future()).stream()
            .filter(t -> Schedules.slot(t).equals("Breakfast"))
            .findFirst()
            .get()
            .optInt("start"));
  }

  @Test
  public void deletingDefaultMealInTemplateDoesNotReappear() {
    JSONObject d = data();
    breakfast(d, 480);
    JSONObject meta =
        Engine.obj("useMealDefaults", true, "disabledMeals", new JSONArray().put("Breakfast"));
    Schedules.saveTemplate(d, "Holiday", "Holiday", new JSONArray(), meta, 127);
    assertTrue(Engine.tasks(d, future()).isEmpty());
    breakfast(d, 510);
    assertTrue(Engine.tasks(d, future()).isEmpty());
  }

  @Test
  public void mealDefaultsCreateSingleReminderAndRespectOffToggle() {
    JSONObject d = data();
    Engine.put(d, "onboarded", true);
    Engine.put(d, "reminderBaselineAt", 0);
    breakfast(d, 480);
    LocalDate date = LocalDate.now();
    long at = date.atStartOfDay(ZoneId.systemDefault()).plusMinutes(480).toInstant().toEpochMilli();
    assertEquals(
        1,
        ReminderPlan.events(d, at - 5 * 60000L - 1000).stream()
            .filter(e -> e.date.equals(date.toString()) && e.title.equals("Breakfast"))
            .count());
    JSONObject times = Engine.copy(Schedules.mealTimes(d));
    Engine.put(times.optJSONObject("Breakfast"), "reminder", false);
    Schedules.saveMealTimes(d, times);
    assertEquals(
        0,
        ReminderPlan.events(d, at - 5 * 60000L - 1000).stream()
            .filter(e -> e.title.equals("Breakfast"))
            .count());
  }

  @Test
  public void addingSavedMealUsesExistingSlotInsteadOfDuplicating() {
    JSONObject d = data();
    breakfast(d, 480);
    Meals.save(
        d,
        future(),
        "Breakfast",
        Engine.obj("title", "Idli", "ingredients", new JSONArray().put("rice"), "minutes", 20));
    Meals.addToPlan(d, future(), "Breakfast", 510, 30);
    assertEquals(1, Engine.tasks(d, future()).size());
    assertEquals("Breakfast", Schedules.slot(Engine.tasks(d, future()).get(0)));
  }

  @Test
  public void staleEditorCannotOverwriteCompletedOrChangedWork() {
    JSONObject d = data();
    Schedules.saveTemplate(d, null, "Office", work(), new JSONObject(), 127);
    JSONArray tasks = Schedules.copy(Engine.array(Engine.day(d, future()), "tasks"));
    String expected = tasks.toString();
    Engine.put(Engine.tasks(d, future()).get(0), "status", "done");
    assertThrows(
        IllegalArgumentException.class, () -> Schedules.saveDay(d, future(), tasks, expected));
    assertEquals("done", Engine.tasks(d, future()).get(0).optString("status"));
  }

  @Test
  public void duplicateMealsAndInvalidTimesAreRejectedBeforeSave() {
    JSONObject d = data();
    JSONArray duplicate =
        new JSONArray()
            .put(Engine.task("Breakfast", 480, 30, false))
            .put(Engine.task("Breakfast", 600, 30, false));
    assertThrows(
        IllegalArgumentException.class,
        () -> Schedules.saveTemplate(d, null, "Bad", duplicate, new JSONObject(), 127));
    assertFalse(Engine.object(d, "routines").has("Bad"));
    JSONObject times = Engine.copy(Schedules.mealTimes(d));
    Engine.put(times, "Lunch", settings(1430));
    assertThrows(IllegalArgumentException.class, () -> Schedules.saveMealTimes(d, times));
    assertFalse(Schedules.mealTimes(d).optJSONObject("Lunch").optBoolean("enabled"));
  }

  @Test
  public void overlappingActivitiesAreDetectedAndBackupRoundTrips() {
    JSONArray tasks =
        new JSONArray()
            .put(Engine.task("Design", 540, 60, false))
            .put(Engine.task("Lunch", 570, 30, false));
    assertTrue(Schedules.overlaps(tasks).contains("Lunch"));
    JSONObject d = data();
    Schedules.saveTemplate(d, null, "Office", work(), new JSONObject(), 127);
    breakfast(d, 480);
    JSONObject copy = Engine.copy(d);
    Engine.validate(copy);
    assertEquals("Office", Schedules.assigned(copy, future()));
    assertEquals(2, Engine.tasks(copy, future()).size());
  }
}
