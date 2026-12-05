package com.joel.forge;

import static org.junit.Assert.*;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.view.*;
import android.widget.*;
import java.time.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowDialog;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "w390dp-h844dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class ScheduleUiTest {
  Application context;
  ActivityController<MainActivity> controller;

  @Before
  public void seed() {
    context = RuntimeEnvironment.getApplication();
    context.getSharedPreferences("forge", 0).edit().clear().commit();
    JSONObject d = Engine.defaults();
    Schedules.migrate(d);
    Engine.put(d, "onboarded", true);
    Engine.put(d, "theme", "dark");
    Engine.put(d, "reminderBaselineAt", 0);
    Engine.put(d, "advanceReminderMinutes", 0);
    Store.replace(context, d);
  }

  @After
  public void close() {
    if (controller != null) controller.pause().stop().destroy();
  }

  MainActivity launch() {
    controller = Robolectric.buildActivity(MainActivity.class).setup();
    return controller.get();
  }

  View root() {
    return controller.get().getWindow().getDecorView();
  }

  View dialog() {
    java.util.List<Dialog> shown = ShadowDialog.getShownDialogs();
    for (int i = shown.size() - 1; i >= 0; i--)
      if (shown.get(i).isShowing()) return shown.get(i).getWindow().getDecorView();
    throw new AssertionError("No visible dialog");
  }

  View text(View v, String s) {
    if (v instanceof TextView && s.contentEquals(((TextView) v).getText())) return v;
    if (v instanceof ViewGroup)
      for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
        View r = text(((ViewGroup) v).getChildAt(i), s);
        if (r != null) return r;
      }
    return null;
  }

  void activity(String name) {
    text(dialog(), "+ Add activity").performClick();
    ((EditText) dialog().findViewWithTag("activity_title")).setText(name);
    dialog().findViewWithTag("apply_activity").performClick();
  }

  JSONObject mealTask() {
    JSONObject t =
        Engine.task(
            "Dinner",
            Engine.minute(LocalTime.now()),
            Math.max(1, Math.min(30, 1440 - Engine.minute(LocalTime.now()))),
            false);
    Engine.put(t, "mealSlot", "Dinner");
    Store.edit(context, d -> Engine.array(Engine.day(d, LocalDate.now()), "tasks").put(t));
    return t;
  }

  Notification notifyMeal() {
    Shadows.shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS);
    PlannerNotifications.dispatch(context, System.currentTimeMillis());
    android.service.notification.StatusBarNotification[] all =
        context.getSystemService(NotificationManager.class).getActiveNotifications();
    for (android.service.notification.StatusBarNotification n : all)
      if ("Dinner"
          .contentEquals(n.getNotification().extras.getCharSequence(Notification.EXTRA_TITLE)))
        return n.getNotification();
    fail("Dinner reminder missing");
    return null;
  }

  void snapshot(View view, String name) {
    view.measure(
        View.MeasureSpec.makeMeasureSpec(390, View.MeasureSpec.EXACTLY),
        View.MeasureSpec.makeMeasureSpec(740, View.MeasureSpec.EXACTLY));
    view.layout(0, 0, 390, 740);
    android.graphics.Bitmap b =
        android.graphics.Bitmap.createBitmap(390, 740, android.graphics.Bitmap.Config.ARGB_8888);
    view.draw(new android.graphics.Canvas(b));
    java.io.File dir = new java.io.File("build/reports/ui");
    assertTrue(dir.isDirectory() || dir.mkdirs());
    try (java.io.OutputStream out =
        new java.io.FileOutputStream(new java.io.File(dir, name + ".png"))) {
      assertTrue(b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out));
    } catch (java.io.IOException e) {
      throw new AssertionError(e);
    }
  }

  @Test
  public void planHasExplicitEditAndNewButtonsAndCancelDiscardsDraft() {
    MainActivity a = launch();
    root().findViewWithTag("nav_plan").performClick();
    assertNotNull(root().findViewWithTag("edit_day_plan"));
    assertNotNull(root().findViewWithTag("new_day_activity"));
    root().findViewWithTag("edit_day_plan").performClick();
    activity("Export poster");
    assertTrue(Engine.tasks(Store.read(a), LocalDate.now()).isEmpty());
    text(dialog(), "Cancel").performClick();
    assertTrue(Engine.tasks(Store.read(a), LocalDate.now()).isEmpty());
  }

  @Test
  public void daySavePersistsOnlyAfterExplicitSaveAndDeleteHasUndo() {
    MainActivity a = launch();
    ScheduleUi.editDay(a, LocalDate.now(), false);
    activity("My activity");
    text(dialog(), "Delete").performClick();
    assertNotNull(dialog().findViewWithTag("undo_activity_delete"));
    dialog().findViewWithTag("undo_activity_delete").performClick();
    snapshot(dialog(), "v14-edit-day-dark");
    dialog().findViewWithTag("save_day_plan").performClick();
    assertEquals(1, Engine.tasks(Store.read(a), LocalDate.now()).size());
    assertEquals(
        "My activity", Engine.tasks(Store.read(a), LocalDate.now()).get(0).optString("title"));
    assertTrue(Engine.day(Store.read(a), LocalDate.now()).optBoolean("dayEdited"));
  }

  @Test
  public void scheduleEditorCreatesUserRoutineWithWeekdayAssignment() {
    MainActivity a = launch();
    ScheduleUi.template(a, null, false);
    ((EditText) dialog().findViewWithTag("schedule_name")).setText("College day");
    dialog().findViewWithTag("assign_day_1").performClick();
    activity("Design work");
    dialog().findViewWithTag("save_schedule").performClick();
    JSONObject d = Store.read(a);
    assertEquals("College day", Engine.object(d, "weekSchedules").optString("1"));
    assertEquals(1, Engine.object(d, "routines").optJSONArray("College day").length());
  }

  @Test
  public void currentMealCardOpensOnlyThatMealsSavedPlan() {
    JSONObject t = mealTask();
    Store.edit(
        context,
        d ->
            Meals.save(
                d,
                LocalDate.now(),
                "Dinner",
                Engine.obj(
                    "title",
                    "Vegetable soup",
                    "ingredients",
                    new JSONArray().put("carrot"),
                    "minutes",
                    20,
                    "notes",
                    "Simmer until tender.")));
    launch();
    assertNotNull(root().findViewWithTag("current_activity"));
    root().findViewWithTag("current_activity").performClick();
    assertNotNull(text(dialog(), "Vegetable soup"));
    assertNotNull(text(dialog(), "Simmer until tender."));
    snapshot(dialog(), "v14-meal-details-dark");
    assertNull(text(dialog(), "Start focus"));
  }

  @Test
  public void missingMealOffersManualChoiceAndAi() {
    mealTask();
    launch();
    root().findViewWithTag("current_activity").performClick();
    assertNotNull(text(dialog(), "Choose meal"));
    assertNotNull(text(dialog(), "Generate with AI"));
  }

  @Test
  public void lockscreenNotificationHasThreeActionsAndStartWorksWithoutActivity() throws Exception {
    JSONObject t = mealTask();
    Notification n = notifyMeal();
    assertEquals(Notification.VISIBILITY_PUBLIC, n.visibility);
    assertEquals(3, n.actions.length);
    assertEquals("Start dinner", n.actions[0].title.toString());
    assertEquals("Skip", n.actions[1].title.toString());
    assertEquals("Change time", n.actions[2].title.toString());
    assertFalse(n.actions[0].isAuthenticationRequired());
    assertFalse(n.actions[1].isAuthenticationRequired());
    assertTrue(n.actions[2].isAuthenticationRequired());
    n.actions[0].actionIntent.send();
    Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
    assertEquals(
        "running",
        Engine.findTask(Store.read(context), Engine.date(), t.optString("id")).optString("status"));
    assertTrue(Engine.object(Store.read(context), "focus").optString("taskId").isEmpty());
  }

  @Test
  public void skipFromNotificationRecordsOutcomeAndStopsFurtherReminder() throws Exception {
    JSONObject t = mealTask();
    Notification n = notifyMeal();
    n.actions[1].actionIntent.send();
    Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
    assertEquals(
        "excused",
        Engine.findTask(Store.read(context), Engine.date(), t.optString("id")).optString("status"));
    assertTrue(ReminderPlan.due(Store.read(context), System.currentTimeMillis()).isEmpty());
  }

  @Test
  public void hiddenLockscreenDetailsUsePrivateVisibility() {
    mealTask();
    Store.edit(context, d -> Engine.put(d, "lockscreenReminders", false));
    assertEquals(Notification.VISIBILITY_PRIVATE, notifyMeal().visibility);
  }

  @Test
  public void staleNotificationDoesNotStartActivityAfterItsTimeChanged() throws Exception {
    JSONObject t = mealTask();
    Notification n = notifyMeal();
    Store.edit(
        context,
        d ->
            Engine.put(
                Engine.findTask(d, Engine.date(), t.optString("id")),
                "start",
                t.optInt("start") == 0 ? 1 : 0));
    n.actions[0].actionIntent.send();
    Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
    assertEquals(
        "pending",
        Engine.findTask(Store.read(context), Engine.date(), t.optString("id")).optString("status"));
  }
}
