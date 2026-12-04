package com.joel.forge;

import static org.junit.Assert.*;

import java.time.*;
import java.util.*;
import org.json.*;
import org.junit.Test;

public class EngineTest {
  @Test
  public void changingRoutineKeepsCompletedEssentialsWithoutDuplicates() {
    JSONObject d = Engine.defaults();
    LocalDate date = LocalDate.parse("2026-12-03");
    JSONObject t =
        Engine.tasks(d, date).stream().filter(x -> x.optBoolean("essential")).findFirst().get();
    String title = t.optString("title");
    Engine.put(t, "status", "done");
    Engine.applyRoutine(d, date, "Workday", 1000);
    assertEquals(
        1, Engine.tasks(d, date).stream().filter(x -> title.equals(x.optString("title"))).count());
    assertTrue(t.optBoolean("essential"));
    assertEquals(1, Engine.essentialCounts(d, date)[0]);
    assertTrue(Engine.essentialCounts(d, date)[1] <= 3);
  }

  @Test
  public void recurrenceUpdatesAlreadyCreatedFutureDay() {
    JSONObject d = Engine.defaults();
    LocalDate date = LocalDate.parse("2026-12-03");
    Engine.day(d, date.plusDays(1));
    Engine.addRecurring(d, Engine.task("New recurring task", 1060, 10, false), 127, date);
    assertTrue(
        Engine.tasks(d, date.plusDays(1)).stream()
            .anyMatch(t -> t.optString("title").equals("New recurring task")));
    assertFalse(
        Engine.tasks(d, date.minusDays(1)).stream()
            .anyMatch(t -> t.optString("title").equals("New recurring task")));
  }

  @Test
  public void recoveryDoesNotScheduleWorkDuringBedtime() {
    JSONObject d = Engine.defaults();
    JSONArray proposal = Engine.recovery(d, LocalDateTime.parse("2026-12-03T23:00:00"));
    for (int i = 0; i < proposal.length(); i++)
      assertEquals("move", proposal.optJSONObject(i).optString("action"));
  }

  @Test
  public void completedActivityCannotBeMovedAway() {
    JSONObject d = Engine.defaults();
    LocalDate date = LocalDate.parse("2026-12-03");
    JSONObject t = Engine.tasks(d, date).get(0);
    Engine.put(t, "status", "done");
    Engine.moveTomorrow(d, t, date, "Outing", 1);
    assertEquals("done", t.optString("status"));
  }

  @Test(expected = IllegalArgumentException.class)
  public void malformedRuleRejectedBeforeRestore() {
    JSONObject d = Engine.defaults();
    Engine.array(d, "rules").put("not a rule");
    Engine.validate(d);
  }

  private final ZoneId zone = ZoneId.of("Asia/Kolkata");

  private ZonedDateTime at(String time) {
    return LocalDateTime.parse(time).atZone(zone);
  }

  @Test
  public void overnightUsesTheStartingNight() {
    JSONObject d = Engine.defaults();
    Engine.put(d, "sleepDays", 1); // Monday night only.
    assertTrue(Engine.sleeping(d, at("2026-12-07T23:00:00")));
    assertTrue(Engine.sleeping(d, at("2026-12-08T06:59:00")));
    assertFalse(Engine.sleeping(d, at("2026-12-08T07:00:00")));
    assertFalse(Engine.sleeping(d, at("2026-12-08T23:00:00")));
  }

  @Test
  public void bedtimeCanBeDuringTheDay() {
    JSONObject d = Engine.defaults();
    Engine.put(d, "sleepStart", 540);
    Engine.put(d, "sleepEnd", 1020);
    assertFalse(Engine.sleeping(d, at("2026-12-03T08:59:00")));
    assertTrue(Engine.sleeping(d, at("2026-12-03T09:00:00")));
    assertFalse(Engine.sleeping(d, at("2026-12-03T17:00:00")));
  }

  @Test
  public void oneNightExceptionDoesNotDisableTomorrow() {
    JSONObject d = Engine.defaults();
    Engine.put(Engine.object(d, "sleepOverrides"), "2026-12-03", Engine.obj("skip", true));
    assertFalse(Engine.sleeping(d, at("2026-12-04T01:00:00")));
    assertTrue(Engine.sleeping(d, at("2026-12-04T23:00:00")));
  }

  @Test
  public void emergencyExitIsImmediateAndExpires() {
    JSONObject d = Engine.defaults();
    Engine.emergency(d, 1000000);
    assertTrue(Engine.bypass(d, 1000000));
    assertTrue(Engine.bypass(d, 1899999));
    assertFalse(Engine.bypass(d, 1900000));
    assertEquals(1, Engine.array(d, "history").length());
  }

  @Test
  public void weeklyLimitsResetWithoutDeletingHistory() {
    JSONObject d = Engine.defaults(), r = Engine.array(d, "rules").optJSONObject(0);
    Engine.logRule(d, r.optString("id"), LocalDate.parse("2026-12-06"));
    assertEquals(1, Engine.ruleCount(d, r, LocalDate.parse("2026-12-06")));
    assertEquals(0, Engine.ruleCount(d, r, LocalDate.parse("2026-12-07")));
    assertEquals(1, Engine.array(d, "ruleLogs").length());
  }

  @Test
  public void resetDayCanBeSunday() {
    JSONObject d = Engine.defaults();
    Engine.put(d, "weekStart", 7);
    JSONObject r = Engine.array(d, "rules").optJSONObject(0);
    Engine.logRule(d, r.optString("id"), LocalDate.parse("2026-12-05"));
    assertEquals(0, Engine.ruleCount(d, r, LocalDate.parse("2026-12-06")));
  }

  @Test
  public void minimumCountsDistinctDays() {
    JSONObject d = Engine.defaults(), r = Engine.array(d, "rules").optJSONObject(1);
    LocalDate date = LocalDate.parse("2026-12-03");
    Engine.logRule(d, r.optString("id"), date);
    Engine.logRule(d, r.optString("id"), date);
    assertEquals(1, Engine.ruleCount(d, r, date));
  }

  @Test
  public void focusDoesNotAccumulatePausedTime() {
    JSONObject d = Engine.defaults();
    LocalDate date = LocalDate.parse("2026-12-03");
    JSONObject t = Engine.tasks(d, date).get(0);
    String id = t.optString("id");
    Engine.startFocus(d, date.toString(), id, false, 1000);
    Engine.pauseFocus(d, 61000);
    assertEquals(60000, Engine.elapsed(Engine.object(d, "focus"), 500000));
    Engine.startFocus(d, date.toString(), id, false, 501000);
    Engine.complete(d, date.toString(), id, 561000);
    assertEquals(120000, t.optLong("focusedMs"));
    assertEquals("done", t.optString("status"));
  }

  @Test
  public void duplicateStartDoesNotLoseFocusTime() {
    JSONObject d = Engine.defaults();
    LocalDate date = LocalDate.parse("2026-12-03");
    JSONObject t = Engine.tasks(d, date).get(0);
    String id = t.optString("id");
    Engine.startFocus(d, date.toString(), id, false, 1000);
    Engine.startFocus(d, date.toString(), id, false, 3000);
    assertEquals(5000, Engine.elapsed(Engine.object(d, "focus"), 6000));
  }

  @Test
  public void smallStepDoesNotCompleteFullTask() {
    JSONObject d = Engine.defaults();
    LocalDate date = LocalDate.parse("2026-12-03");
    JSONObject t = Engine.tasks(d, date).get(0);
    Engine.startFocus(d, date.toString(), t.optString("id"), true, 1000);
    Engine.complete(d, date.toString(), t.optString("id"), 301000);
    assertEquals("small", t.optString("status"));
    assertTrue(Engine.actionable(t));
  }

  @Test
  public void movingTaskKeepsHistoryAndAvoidsDuplicateTomorrow() {
    JSONObject d = Engine.defaults();
    LocalDate date = LocalDate.parse("2026-12-03");
    JSONObject t = Engine.tasks(d, date).get(0);
    int before = Engine.tasks(d, date.plusDays(1)).size();
    Engine.moveTomorrow(d, t, date, "Outing", 1);
    assertEquals("moved", t.optString("status"));
    assertEquals(before, Engine.tasks(d, date.plusDays(1)).size());
    assertTrue(Engine.day(d, date).optBoolean("adjusted"));
  }

  @Test
  public void exceptionDoesNotChangeCompletedTasksOrWeeklyRules() {
    JSONObject d = Engine.defaults();
    LocalDate date = LocalDate.parse("2026-12-03");
    JSONObject t = Engine.tasks(d, date).get(0);
    Engine.put(t, "status", "done");
    String rules = d.optJSONArray("rules").toString();
    Map<String, String> actions = new HashMap<>();
    for (JSONObject task : Engine.tasks(d, date)) actions.put(task.optString("id"), "excuse");
    Engine.exception(d, date, 0, 1440, "Function", actions, 1);
    assertEquals("done", t.optString("status"));
    assertEquals(rules, d.optJSONArray("rules").toString());
  }

  @Test
  public void overnightOutingAdjustsNextMorning() {
    JSONObject d = Engine.defaults();
    LocalDate date = LocalDate.parse("2026-12-03");
    JSONObject morning = Engine.tasks(d, date.plusDays(1)).get(0);
    Map<String, String> actions = new HashMap<>();
    actions.put(morning.optString("id"), "excuse");
    Engine.exception(d, date, 1320, 1920, "Travel", actions, 1);
    assertEquals("excused", morning.optString("status"));
    assertTrue(Engine.day(d, date.plusDays(1)).optBoolean("adjusted"));
  }

  @Test
  public void recoveryIsPreviewOnlyUntilApplied() {
    JSONObject d = Engine.defaults();
    LocalDateTime now = LocalDateTime.parse("2026-12-03T19:00:00");
    Engine.day(d, now.toLocalDate());
    String before = d.toString();
    JSONArray proposal = Engine.recovery(d, now);
    assertEquals(before, d.toString());
    assertTrue(proposal.length() > 0);
  }

  @Test
  public void recoveryNeverSchedulesPastBedtime() {
    JSONObject d = Engine.defaults();
    JSONArray proposal = Engine.recovery(d, LocalDateTime.parse("2026-12-03T20:00:00"));
    for (int i = 0; i < proposal.length(); i++) {
      JSONObject p = proposal.optJSONObject(i);
      if ("reschedule".equals(p.optString("action")))
        assertTrue(p.optInt("start") + p.optInt("duration") <= 1350);
    }
  }

  @Test
  public void backupRoundTripPreservesRulesAndTasks() throws Exception {
    JSONObject d = Engine.defaults();
    Engine.day(d, LocalDate.parse("2026-12-03"));
    JSONObject restored = new JSONObject(d.toString());
    Engine.validate(restored);
    assertEquals(Engine.array(d, "rules").toString(), Engine.array(restored, "rules").toString());
  }

  @Test(expected = IllegalArgumentException.class)
  public void malformedBackupRejected() {
    Engine.validate(Engine.obj("schema", 99));
  }

  @Test(expected = IllegalArgumentException.class)
  public void taskBeyondMidnightRejected() {
    Engine.validateTask(Engine.task("Too long", 1430, 30, false));
  }

  @Test
  public void recurringDaysMatchWeekdays() {
    JSONObject d = Engine.defaults(), r = Engine.task("Custom", 1100, 10, false);
    Engine.put(r, "repeatDays", 31);
    Engine.array(d, "recurring").put(r);
    assertTrue(
        Engine.tasks(d, LocalDate.parse("2026-12-04")).stream()
            .anyMatch(t -> "Custom".equals(t.optString("title"))));
    assertFalse(
        Engine.tasks(d, LocalDate.parse("2026-12-05")).stream()
            .anyMatch(t -> "Custom".equals(t.optString("title"))));
  }
}
