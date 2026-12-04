package com.joel.forge;

import static org.junit.Assert.*;

import java.time.*;
import java.util.*;
import org.json.*;
import org.junit.Test;

public class PlannerTest {
  private final LocalDate date = LocalDate.of(2026, 12, 4);

  private JSONObject state() {
    JSONObject d = Engine.defaults();
    Engine.put(d, "onboarded", true);
    Engine.put(d, "reminderBaselineAt", 0);
    return d;
  }

  private long at(String time) {
    return LocalDateTime.parse("2026-12-04T" + time)
        .atZone(ZoneId.systemDefault())
        .toInstant()
        .toEpochMilli();
  }

  private JSONObject todo(JSONObject d, String name, String date) {
    JSONObject t = Planner.todo(name, date);
    Planner.save(d, t);
    return t;
  }

  @Test
  public void newDaysAreEmptyAndSleepIsOptIn() {
    JSONObject d = Engine.defaults();
    assertTrue(Engine.tasks(d, date).isEmpty());
    assertTrue(Engine.tasks(d, date.plusDays(1)).isEmpty());
    assertFalse(d.optBoolean("sleepEnabled"));
    assertEquals("Your plan", Engine.day(d, date).optString("routine"));
    assertTrue(Engine.object(d, "routines").length() > 0);
  }

  @Test
  public void explicitRecurringActivitiesStillAppear() {
    JSONObject d = state();
    Engine.addRecurring(d, Engine.task("My work", 540, 60, false), 31, date);
    assertEquals(1, Engine.tasks(d, date.plusDays(3)).size());
    assertTrue(Engine.tasks(d, date.plusDays(1)).isEmpty());
  }

  @Test
  public void migrationPreservesExistingDaysAndConvertsInboxOnce() {
    JSONObject d = state();
    d.remove("plannerVersion");
    Engine.put(d, "autoRoutine", true);
    Engine.day(d, date);
    String existing = Engine.day(d, date).toString();
    Engine.array(d, "inbox").put(Engine.obj("id", "a", "text", "Idea", "done", true));
    Planner.migrate(d);
    assertEquals(existing, Engine.day(d, date).toString());
    assertTrue(Engine.tasks(d, date.plusDays(2)).isEmpty());
    assertEquals(1, Planner.todos(d, "", null, true).size());
    Planner.migrate(d);
    assertEquals(1, Planner.todos(d, "", null, true).size());
  }

  @Test
  public void completingTodoDoesNotCompleteWorkBlock() {
    JSONObject d = state(), b = Engine.task("Work", 540, 480, false);
    Engine.array(Engine.day(d, date), "tasks").put(b);
    JSONObject t = todo(d, "Send poster", date.toString());
    Engine.put(t, "blockId", b.optString("id"));
    Planner.complete(d, t.optString("id"), true, 1);
    assertEquals("pending", b.optString("status"));
    assertEquals(1, Planner.todos(d, date.toString(), b.optString("id"), true).size());
    assertTrue(Planner.todos(d, date.toString(), b.optString("id"), false).isEmpty());
  }

  @Test
  public void movesKeepHistoryAndClearOldLinkAndReminder() {
    JSONObject d = state(), t = todo(d, "Poster", date.toString());
    Engine.put(t, "blockId", "work");
    Engine.put(t, "remindAt", 100);
    Planner.move(d, t.optString("id"), date.plusDays(1).toString(), 200);
    assertEquals(date.plusDays(1).toString(), t.optString("date"));
    assertEquals("", t.optString("blockId"));
    assertEquals(0, t.optLong("remindAt"));
    assertEquals(1, Engine.array(d, "todos").length());
    assertEquals(1, Engine.array(d, "history").length());
  }

  @Test
  public void completionCancelsExplicitReminder() {
    JSONObject d = state(), t = todo(d, "Call", date.toString());
    Engine.put(t, "remindAt", at("10:00"));
    Planner.complete(d, t.optString("id"), true, at("09:00"));
    assertTrue(ReminderPlan.events(d, at("09:00")).isEmpty());
  }

  @Test
  public void estimatedLoadWarnsWithoutBlockingSave() {
    JSONObject d = state(), b = Engine.task("Work", 540, 60, false);
    Engine.array(Engine.day(d, date), "tasks").put(b);
    JSONObject first = todo(d, "First", date.toString());
    Engine.put(first, "blockId", b.optString("id"));
    Engine.put(first, "minutes", 45);
    JSONObject second = Planner.todo("Second", date.toString());
    Engine.put(second, "blockId", b.optString("id"));
    Engine.put(second, "minutes", 30);
    assertFalse(Planner.capacityWarning(d, second).isEmpty());
    Planner.save(d, second);
    assertEquals(75, Planner.load(d, date, b.optString("id"), ""));
  }

  @Test
  public void overlapAndBufferWarningsAreAccurate() {
    JSONObject d = state();
    Engine.array(Engine.day(d, date), "tasks").put(Engine.task("Lunch", 780, 30, false));
    assertTrue(Planner.activityWarning(d, date, Engine.task("Next", 815, 10, false)).isEmpty());
    assertTrue(
        Planner.activityWarning(d, date, Engine.task("Next", 812, 10, false)).contains("buffer"));
    assertTrue(
        Planner.activityWarning(d, date, Engine.task("Next", 800, 10, false)).contains("Overlaps"));
  }

  @Test
  public void nextSuggestionFitsGapAndDoesNotUseFutureWork() {
    JSONObject d = state(), b = Engine.task("Meeting", 615, 60, false);
    Engine.array(Engine.day(d, date), "tasks").put(b);
    JSONObject longTask = todo(d, "Long", date.toString());
    Engine.put(longTask, "minutes", 30);
    JSONObject shortTask = todo(d, "Short", date.toString());
    Engine.put(shortTask, "minutes", 10);
    JSONObject linked = todo(d, "During meeting", date.toString());
    Engine.put(linked, "blockId", b.optString("id"));
    Engine.put(linked, "minutes", 2);
    assertEquals(10, Planner.available(d, date.atTime(10, 0)));
    assertEquals(
        shortTask.optString("id"), Planner.next(d, date.atTime(10, 0), 30).optString("id"));
  }

  @Test
  public void noSuggestionDuringOuting() {
    JSONObject d = state();
    todo(d, "Task", date.toString());
    Engine.put(d, "outing", Engine.obj("start", at("09:00"), "end", at("11:00")));
    assertNull(Planner.next(d, date.atTime(10, 0), 30));
  }

  @Test
  public void restartParksOldWorkWithoutTouchingTodayOrCompleted() {
    JSONObject d = state(),
        old = todo(d, "Old", date.minusDays(1).toString()),
        current = todo(d, "Today", date.toString()),
        done = todo(d, "Done", date.minusDays(1).toString());
    Planner.complete(d, done.optString("id"), true, 1);
    JSONObject b = Engine.task("Old block", 600, 30, false);
    Engine.array(Engine.day(d, date.minusDays(1)), "tasks").put(b);
    Planner.restart(d, date, 2);
    assertEquals("", old.optString("date"));
    assertEquals(date.toString(), current.optString("date"));
    assertEquals(date.minusDays(1).toString(), done.optString("date"));
    assertTrue(done.optBoolean("done"));
    assertEquals("excused", b.optString("status"));
    assertEquals(3, Engine.array(d, "todos").length());
  }

  @Test(expected = IllegalArgumentException.class)
  public void priorityLimitIsThree() {
    JSONObject d = state();
    for (int i = 0; i < 4; i++) {
      JSONObject t = todo(d, "Task " + i, date.toString());
      Planner.priority(d, t.optString("id"), true);
    }
  }

  @Test
  public void remindersAtSameTimeAreAllDeliveredOnce() {
    JSONObject d = state();
    for (int i = 0; i < 2; i++) {
      JSONObject t = todo(d, "Task " + i, date.toString());
      Engine.put(t, "remindAt", at("10:00"));
    }
    List<ReminderPlan.Event> due = ReminderPlan.due(d, at("10:00"));
    assertEquals(2, due.size());
    ReminderPlan.mark(d, due, at("10:00"));
    assertTrue(ReminderPlan.due(d, at("10:00")).isEmpty());
  }

  @Test
  public void linkedBlockStartAndEndHaveUsefulReminders() {
    JSONObject d = state(), b = Engine.task("Work", 600, 60, false);
    Engine.array(Engine.day(d, date), "tasks").put(b);
    JSONObject t = todo(d, "Poster", date.toString());
    Engine.put(t, "blockId", b.optString("id"));
    List<ReminderPlan.Event> start = ReminderPlan.due(d, at("10:00"));
    assertEquals("block", start.get(0).type);
    ReminderPlan.mark(d, start, at("10:00"));
    assertEquals("end", ReminderPlan.due(d, at("11:00")).get(0).type);
  }

  @Test
  public void completingLastLinkedTodoDoesNotRepeatStartNotification() {
    JSONObject d = state(), b = Engine.task("Work", 600, 60, false);
    Engine.array(Engine.day(d, date), "tasks").put(b);
    JSONObject t = todo(d, "Poster", date.toString());
    Engine.put(t, "blockId", b.optString("id"));
    ReminderPlan.mark(d, ReminderPlan.due(d, at("10:00")), at("10:00"));
    Planner.complete(d, t.optString("id"), true, at("10:01"));
    assertTrue(ReminderPlan.due(d, at("10:02")).isEmpty());
  }

  @Test
  public void outingPostponesButDoesNotDeleteReminder() {
    JSONObject d = state(), t = todo(d, "Task", date.toString());
    Engine.put(t, "remindAt", at("10:00"));
    Engine.put(
        d,
        "outing",
        Engine.obj("start", at("09:00"), "end", at("11:00"), "postponeReminders", true));
    assertTrue(ReminderPlan.due(d, at("10:00")).isEmpty());
    assertEquals(1, ReminderPlan.due(d, at("11:00")).size());
    assertEquals(at("10:00"), t.optLong("remindAt"));
    Engine.put(Engine.object(d, "outing"), "postponeReminders", false);
    assertEquals(1, ReminderPlan.due(d, at("10:00")).size());
  }

  @Test
  public void disablingRemindersStopsAllTodoAlarms() {
    JSONObject d = state(), t = todo(d, "Task", date.toString());
    Engine.put(t, "remindAt", at("10:00"));
    Engine.put(d, "reminders", false);
    assertEquals(Long.MAX_VALUE, ReminderPlan.next(d, at("09:00")));
  }

  @Test
  public void migrationBaselineAvoidsOldNotificationFlood() {
    JSONObject d = state(), t = todo(d, "Task", date.toString());
    Engine.put(t, "remindAt", at("09:00"));
    Engine.put(d, "reminderBaselineAt", at("10:00"));
    assertTrue(ReminderPlan.due(d, at("10:00")).isEmpty());
  }

  @Test
  public void closingReminderIsOptIn() {
    JSONObject d = state();
    assertTrue(ReminderPlan.events(d, at("09:00")).isEmpty());
    Engine.put(d, "closingEnabled", true);
    Engine.put(d, "closingMinute", 600);
    assertEquals("closing", ReminderPlan.due(d, at("10:00")).get(0).type);
  }

  @Test
  public void backupsRoundTripNewDataAndValidate() {
    JSONObject d = state();
    todo(d, "Task", date.toString());
    Meals.saveDraft(d, Meals.draft(d, date, 1), false);
    JSONObject restored = Engine.copy(d);
    Engine.validate(restored);
    assertEquals(1, Planner.todos(restored, date.toString(), null, true).size());
    assertNotNull(Meals.saved(restored, date, "Breakfast"));
  }

  @Test
  public void nextTaskDoesNotCrossChosenBedtime() {
    JSONObject d = state();
    Engine.put(d, "sleepEnabled", true);
    Engine.put(d, "sleepStart", 1320);
    assertEquals(5, Planner.available(d, date.atTime(21, 55)));
  }

  @Test
  public void completedBlockStillOffersUnfinishedTodoReview() {
    JSONObject d = state(), b = Engine.task("Work", 600, 60, false);
    Engine.put(b, "status", "done");
    Engine.array(Engine.day(d, date), "tasks").put(b);
    JSONObject t = todo(d, "Poster", date.toString());
    Engine.put(t, "blockId", b.optString("id"));
    assertEquals("end", ReminderPlan.due(d, at("11:00")).get(0).type);
  }
}
