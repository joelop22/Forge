package com.joel.forge;

import static org.junit.Assert.*;

import java.time.*;
import org.json.*;
import org.junit.Test;

public class ActivityActionsTest {
  LocalDate date = LocalDate.now().plusDays(1);

  long at(int minute) {
    return date.atStartOfDay(ZoneId.systemDefault()).plusMinutes(minute).toInstant().toEpochMilli();
  }

  JSONObject data() {
    JSONObject d = Engine.defaults();
    Schedules.migrate(d);
    return d;
  }

  JSONObject add(JSONObject d, String title) {
    JSONObject t = Engine.task(title, 720, 30, false);
    Engine.array(Engine.day(d, date), "tasks").put(t);
    return t;
  }

  @Test
  public void startMealDoesNotEnableFocusRestrictionsAndIsIdempotent() {
    JSONObject d = data(), t = add(d, "Lunch");
    String id = t.optString("id");
    assertTrue(ActivityActions.apply(d, date.toString(), id, 720, "START", at(715)));
    assertEquals("running", t.optString("status"));
    assertEquals(at(715), t.optLong("actualStartedAt"));
    assertTrue(Engine.object(d, "focus").optString("taskId").isEmpty());
    assertFalse(ActivityActions.apply(d, date.toString(), id, 720, "START", at(716)));
    assertEquals(id, Engine.current(d, date.atTime(11, 56)).optString("id"));
  }

  @Test
  public void skipRecordsHistoryAndDoesNotAffectTemplate() {
    JSONObject d = data(), t = add(d, "Lunch");
    String template = Engine.object(d, "routines").toString();
    assertTrue(ActivityActions.apply(d, date.toString(), t.optString("id"), 720, "SKIP", at(715)));
    assertEquals("excused", t.optString("status"));
    assertTrue(Engine.day(d, date).optBoolean("dayEdited"));
    assertEquals(template, Engine.object(d, "routines").toString());
    assertTrue(Engine.array(d, "history").length() > 0);
  }

  @Test
  public void staleChangedRemovedAndFinishedTargetsAreIgnored() {
    JSONObject d = data(), t = add(d, "Lunch");
    String id = t.optString("id");
    assertFalse(ActivityActions.apply(d, date.toString(), id, 700, "START", at(715)));
    Engine.put(t, "status", "done");
    assertFalse(ActivityActions.apply(d, date.toString(), id, 720, "SKIP", at(715)));
    assertFalse(ActivityActions.apply(d, date.toString(), "removed", 720, "START", at(715)));
    assertEquals("done", t.optString("status"));
  }

  @Test
  public void expiredStartCannotCreateAnUnexpectedFocusSession() {
    JSONObject d = data(), t = add(d, "Work");
    assertFalse(
        ActivityActions.apply(d, date.toString(), t.optString("id"), 720, "START", at(751)));
    assertTrue(Engine.object(d, "focus").optString("taskId").isEmpty());
  }

  @Test
  public void changeTimeIsDateOnlyAndRejectsStaleAndPastTimes() {
    JSONObject d = data(), t = add(d, "Dinner");
    String id = t.optString("id");
    ActivityActions.reschedule(d, date.toString(), id, 720, 780, at(715));
    assertEquals(780, t.optInt("start"));
    assertTrue(Engine.day(d, date).optBoolean("dayEdited"));
    assertThrows(
        IllegalArgumentException.class,
        () -> ActivityActions.reschedule(d, date.toString(), id, 720, 800, at(715)));
    assertThrows(
        IllegalArgumentException.class,
        () -> ActivityActions.reschedule(d, date.toString(), id, 780, 700, at(715)));
    assertEquals(780, t.optInt("start"));
  }

  @Test
  public void advanceReminderIsOneEventAndDoesNotRepeatAtStart() {
    JSONObject d = data(), t = add(d, "Dinner");
    Engine.put(d, "onboarded", true);
    Engine.put(d, "reminderBaselineAt", 0);
    assertEquals(1, ReminderPlan.due(d, at(715)).size());
    ReminderPlan.mark(d, ReminderPlan.due(d, at(715)), at(715));
    assertTrue(ReminderPlan.due(d, at(720)).isEmpty());
    assertEquals("pending", t.optString("status"));
  }
}
