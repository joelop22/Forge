package com.joel.forge;

import static org.junit.Assert.*;

import android.Manifest;
import android.app.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.io.*;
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
public class PlannerUiTest {
  Application context;
  ActivityController<MainActivity> controller;

  @Before
  public void seed() {
    context = RuntimeEnvironment.getApplication();
    context.getSharedPreferences("forge", 0).edit().clear().commit();
    JSONObject d = Engine.defaults();
    Engine.put(d, "onboarded", true);
    Engine.put(d, "theme", "dark");
    Engine.put(d, "reminderBaselineAt", 0);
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

  View root(Activity a) {
    return ((ViewGroup) a.findViewById(android.R.id.content)).getChildAt(0);
  }

  View text(View root, String s) {
    if (root instanceof TextView && s.contentEquals(((TextView) root).getText())) return root;
    if (root instanceof ViewGroup)
      for (int i = 0; i < ((ViewGroup) root).getChildCount(); i++) {
        View match = text(((ViewGroup) root).getChildAt(i), s);
        if (match != null) return match;
      }
    return null;
  }

  void screenshot(View v, String name, int width, int height) throws Exception {
    v.measure(
        View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
        View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
    v.layout(0, 0, width, height);
    Bitmap b = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
    v.draw(new Canvas(b));
    File dir = new File("build/reports/ui");
    assertTrue(dir.isDirectory() || dir.mkdirs());
    try (OutputStream out = new FileOutputStream(new File(dir, name + ".png"))) {
      assertTrue(b.compress(Bitmap.CompressFormat.PNG, 100, out));
    }
  }

  @Test
  public void firstDayHasNoSampleScheduleAndQuickAddNeedsOnlyTitle() throws Exception {
    MainActivity a = launch();
    assertTrue(Engine.tasks(Store.read(a), LocalDate.now()).isEmpty());
    assertNotNull(text(root(a), "Create your day."));
    root(a).findViewWithTag("add_todo").performClick();
    Dialog dialog = ShadowDialog.getLatestDialog();
    EditText title = dialog.getWindow().getDecorView().findViewWithTag("quick_todo_title");
    title.setText("Send poster for approval");
    dialog.getWindow().getDecorView().findViewWithTag("quick_todo_save").performClick();
    assertEquals(1, Planner.todos(Store.read(a), Engine.date(), null, false).size());
    assertNotNull(text(root(a), "Send poster for approval"));
    screenshot(root(a), "v12-today-dark", 390, 844);
  }

  @Test
  public void inboxDoesNotForceADateAndCanMoveLater() {
    MainActivity a = launch();
    PlannerUi.quickAdd(a, "", "");
    Dialog dialog = ShadowDialog.getLatestDialog();
    ((EditText) dialog.getWindow().getDecorView().findViewWithTag("quick_todo_title"))
        .setText("Remember a design idea");
    dialog.getWindow().getDecorView().findViewWithTag("quick_todo_save").performClick();
    JSONObject t = Planner.todos(Store.read(a), "", null, false).get(0);
    PlannerUi.details(a, t.optString("id"));
    text(ShadowDialog.getLatestDialog().getWindow().getDecorView(), "Move to tomorrow")
        .performClick();
    assertTrue(Planner.todos(Store.read(a), "", null, false).isEmpty());
    assertEquals(
        1,
        Planner.todos(Store.read(a), LocalDate.now().plusDays(1).toString(), null, false).size());
  }

  @Test
  public void todoWidgetUsesStableIdAndCompletesOnlyThatTodo() throws Exception {
    JSONObject t = Planner.todo("Export print PDF", Engine.date());
    Store.edit(context, d -> Planner.save(d, t));
    MainActivity a = launch();
    View widget =
        ForgeWidget.views(context, 71, false, Store.read(context))
            .apply(context, new FrameLayout(context));
    screenshot(widget, "v12-widget-todo-dark", 342, 174);
    assertEquals(
        "Export print PDF",
        ((TextView) widget.findViewById(R.id.widget_title)).getText().toString());
    widget.findViewById(R.id.widget_primary).performClick();
    Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
    assertTrue(Planner.find(Store.read(context), t.optString("id")).optBoolean("done"));
    assertTrue(Engine.tasks(Store.read(context), LocalDate.now()).isEmpty());
  }

  @Test
  public void reminderActionsCompleteAndSnoozeWithoutOpeningApp() throws Exception {
    Shadows.shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS);
    long now = System.currentTimeMillis();
    JSONObject t = Planner.todo("Send approval", Engine.date());
    Engine.put(t, "remindAt", now - 1000);
    Store.edit(context, d -> Planner.save(d, t));
    PlannerNotifications.dispatch(context, now);
    NotificationManager nm = context.getSystemService(NotificationManager.class);
    assertEquals(1, nm.getActiveNotifications().length);
    Notification n = nm.getActiveNotifications()[0].getNotification();
    assertEquals("Done", n.actions[0].title.toString());
    assertEquals("Remind later", n.actions[1].title.toString());
    assertEquals("Open", n.actions[2].title.toString());
    n.actions[1].actionIntent.send();
    Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
    assertTrue(
        Planner.find(Store.read(context), t.optString("id")).optLong("remindAt")
            >= now + 14 * 60000L);
    Engine.put(t, "remindAt", now - 1000);
    Store.edit(
        context,
        d -> {
          Planner.save(d, t);
          Engine.put(d, "reminderLedger", new JSONObject());
        });
    PlannerNotifications.dispatch(context, now);
    nm.getActiveNotifications()[0].getNotification().actions[0].actionIntent.send();
    Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
    assertTrue(Planner.find(Store.read(context), t.optString("id")).optBoolean("done"));
  }

  @Test
  public void mealPlanPreviewDoesNotCreateTimetableUntilTimeChosen() throws Exception {
    MainActivity a = launch();
    JSONArray draft = Meals.draft(Store.read(a), LocalDate.now(), 1);
    Store.edit(a, d -> Meals.saveDraft(d, draft, false));
    assertTrue(Engine.tasks(Store.read(a), LocalDate.now()).isEmpty());
    MealUi.open(a, LocalDate.now());
    Dialog dialog = ShadowDialog.getLatestDialog();
    assertNotNull(text(dialog.getWindow().getDecorView(), "Shopping list · next 7 days"));
    screenshot(dialog.getWindow().getDecorView(), "v12-meals-dark", 390, 844);
    Store.edit(a, d -> Meals.addToPlan(d, LocalDate.now(), "Lunch", 780, 30));
    assertEquals(1, Engine.tasks(Store.read(a), LocalDate.now()).size());
  }

  @Test
  public void closingAndPlanningFeaturesStayAccessibleInLightTheme() throws Exception {
    Store.edit(
        context,
        d -> {
          Engine.put(d, "theme", "light");
          Planner.save(d, Planner.todo("Finish the design", Engine.date()));
        });
    MainActivity a = launch();
    assertNotNull(text(root(a), "What next?"));
    assertNotNull(text(root(a), "Close the day"));
    text(root(a), "Close the day").performClick();
    Dialog closing = ShadowDialog.getLatestDialog();
    assertNotNull(text(closing.getWindow().getDecorView(), "Pick tomorrow’s top three"));
    Ui.closeDialogs(a);
    screenshot(root(a), "v12-today-light", 390, 844);
    a.getWindow().getDecorView().findViewWithTag("nav_life").performClick();
    assertNotNull(text(root(a), "Meal planner"));
    assertNotNull(text(root(a), "Planning preferences"));
  }
}
