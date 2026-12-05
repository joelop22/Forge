package com.joel.forge;

import static org.junit.Assert.*;

import java.time.*;
import java.util.*;
import org.json.*;
import org.junit.Test;

public class AlarmPlanTest {
  @Test
  public void savingSevenAmAlsoUpdatesOldManualElevenThirtyEnd() {
    JSONObject d = data();
    Engine.put(d, "sleepManualUntil", at("2026-12-05T11:30"));
    SleepTimes.save(
        d, true, 1350, 420, 127, Instant.ofEpochMilli(at("2026-12-05T06:00")).atZone(india));
    assertEquals(at("2026-12-05T07:00"), d.optLong("sleepManualUntil"));
  }

  @Test
  public void disablingSleepAlsoEndsAnActiveManualSession() {
    JSONObject d = data();
    Engine.put(d, "sleepManualUntil", at("2026-12-05T11:30"));
    SleepTimes.save(
        d, false, 1350, 420, 127, Instant.ofEpochMilli(at("2026-12-05T06:00")).atZone(india));
    assertEquals(0, d.optLong("sleepManualUntil"));
    assertFalse(Engine.sleeping(d, Instant.ofEpochMilli(at("2026-12-05T06:00")).atZone(india)));
  }

  final ZoneId india = ZoneId.of("Asia/Kolkata");

  JSONObject data() {
    JSONObject d = Engine.defaults();
    Engine.put(d, "onboarded", true);
    Engine.put(d, "sleepEnabled", true);
    Engine.put(d, "sleepStart", 1350);
    Engine.put(d, "sleepEnd", 420);
    return d;
  }

  long at(String local) {
    return LocalDateTime.parse(local).atZone(india).toInstant().toEpochMilli();
  }

  @Test
  public void wakeAtSevenInIndiaUsesOneTimezoneConversion() {
    JSONObject d = data();
    long now = at("2026-12-05T06:00");
    AlarmPlan.Event e =
        AlarmPlan.events(d, now, india).stream()
            .filter(x -> x.type.equals("wake") && x.at > now)
            .findFirst()
            .get();
    assertEquals(Instant.parse("2026-12-05T01:30:00Z").toEpochMilli(), e.at);
    assertEquals(at("2026-12-05T07:00"), e.at);
  }

  @Test
  public void oldWakeNeverPopsAtElevenThirty() {
    JSONObject d = data();
    assertFalse(
        AlarmPlan.current(
            d, "wake:2026-12-04", "wake", at("2026-12-05T07:00"), at("2026-12-05T11:30"), india));
    assertTrue(
        AlarmPlan.current(
            d,
            "wake:2026-12-04",
            "wake",
            at("2026-12-05T07:00"),
            at("2026-12-05T07:00:15"),
            india));
  }

  @Test
  public void changedScheduleAndSkippedNightRejectOldAlarm() {
    JSONObject d = data();
    long scheduled = at("2026-12-05T07:00");
    Engine.put(d, "sleepEnd", 480);
    assertFalse(AlarmPlan.current(d, "wake:2026-12-04", "wake", scheduled, scheduled, india));
    Engine.put(d, "sleepEnd", 420);
    Engine.put(Engine.object(d, "sleepOverrides"), "2026-12-04", Engine.obj("skip", true));
    assertFalse(AlarmPlan.current(d, "wake:2026-12-04", "wake", scheduled, scheduled, india));
  }

  @Test
  public void eveningSleepAndNextMorningAreIndependentEvents() {
    JSONObject d = data();
    long now = at("2026-12-04T20:00");
    List<AlarmPlan.Event> events = AlarmPlan.events(d, now, india);
    assertTrue(
        events.stream()
            .anyMatch(e -> e.key.equals("sleep:2026-12-04") && e.at == at("2026-12-04T22:30")));
    assertTrue(
        events.stream()
            .anyMatch(e -> e.key.equals("wake:2026-12-04") && e.at == at("2026-12-05T07:00")));
    assertTrue(
        events.stream()
            .anyMatch(e -> e.key.equals("wake:2026-12-05") && e.at == at("2026-12-06T07:00")));
  }

  @Test
  public void oneNightOverrideHasItsOwnWakeTime() {
    JSONObject d = data();
    Engine.put(
        Engine.object(d, "sleepOverrides"), "2026-12-04", Engine.obj("start", 1380, "end", 510));
    assertTrue(
        AlarmPlan.events(d, at("2026-12-04T20:00"), india).stream()
            .anyMatch(e -> e.key.equals("wake:2026-12-04") && e.at == at("2026-12-05T08:30")));
  }

  @Test
  public void alarmIsRecomputedInNewPhoneTimezone() {
    JSONObject d = data();
    long now = at("2026-12-05T06:00");
    long utc =
        AlarmPlan.events(d, now, ZoneId.of("UTC")).stream()
            .filter(e -> e.key.equals("wake:2026-12-04"))
            .findFirst()
            .get()
            .at;
    assertEquals(Instant.parse("2026-12-05T07:00:00Z").toEpochMilli(), utc);
  }

  @Test
  public void futureOrDisabledWakeIsRejected() {
    JSONObject d = data();
    long scheduled = at("2026-12-05T07:00");
    assertFalse(AlarmPlan.current(d, "wake:2026-12-04", "wake", scheduled, scheduled - 1, india));
    Engine.put(d, "sleepEnabled", false);
    assertFalse(AlarmPlan.current(d, "wake:2026-12-04", "wake", scheduled, scheduled, india));
  }

  @Test
  public void lateMealAndTaskRemindersAreNotReplayedHoursLater() {
    JSONObject d = data();
    Engine.put(d, "sleepEnabled", false);
    Engine.put(d, "reminderBaselineAt", 0);
    LocalDate date = LocalDate.now();
    Engine.array(Engine.day(d, date), "tasks").put(Engine.task("Breakfast", 420, 30, false));
    long late = date.atTime(11, 30).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    assertTrue(ReminderPlan.due(d, late).isEmpty());
  }
}
