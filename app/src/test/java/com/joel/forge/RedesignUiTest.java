package com.joel.forge;

import static org.junit.Assert.*;

import android.app.*;
import android.content.*;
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
public class RedesignUiTest {
  private Application context;
  private ActivityController<MainActivity> controller;

  @Before
  public void seed() {
    context = RuntimeEnvironment.getApplication();
    context.getSharedPreferences("forge", 0).edit().clear().commit();
    JSONObject d = Engine.defaults();
    Engine.put(d, "onboarded", true);
    Engine.put(d, "sleepEnabled", false);
    Engine.put(d, "theme", "dark");
    int now = Math.min(1380, Math.max(500, Engine.minute(LocalTime.now())));
    JSONArray tasks = new JSONArray();
    JSONObject walk = Engine.task("20-minute walk", 450, 20, true);
    Engine.put(walk, "status", "done");
    tasks.put(walk);
    tasks.put(Engine.task("Coding practice", now, 30, true));
    tasks.put(Engine.task("Dinner", Math.min(1410, now + 35), 20, false));
    tasks.put(Engine.task("Tidy my desk", 1430, 10, true));
    Engine.put(Engine.day(d, LocalDate.now()), "tasks", tasks);
    Store.replace(context, d);
  }

  @After
  public void close() {
    if (controller != null) controller.pause().stop().destroy();
  }

  private MainActivity launch() {
    controller = Robolectric.buildActivity(MainActivity.class).setup();
    return controller.get();
  }

  private View tagged(Activity a, String tag) {
    return a.getWindow().getDecorView().findViewWithTag(tag);
  }

  private ViewGroup root(Activity a) {
    return (ViewGroup) ((ViewGroup) a.findViewById(android.R.id.content)).getChildAt(0);
  }

  private void layout(View view, int width, int height) {
    view.measure(
        View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
        View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
    view.layout(0, 0, width, height);
  }

  private View text(View root, String expected) {
    if (root instanceof TextView && expected.contentEquals(((TextView) root).getText()))
      return root;
    if (root instanceof ViewGroup) {
      ViewGroup group = (ViewGroup) root;
      for (int i = 0; i < group.getChildCount(); i++) {
        View found = text(group.getChildAt(i), expected);
        if (found != null) return found;
      }
    }
    return null;
  }

  private void screenshot(View root, String name, int width, int height) throws Exception {
    layout(root, width, height);
    Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
    root.draw(new Canvas(bitmap));
    File directory = new File("build/reports/ui");
    assertTrue(directory.isDirectory() || directory.mkdirs());
    try (OutputStream stream = new FileOutputStream(new File(directory, name + ".png"))) {
      assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream));
    }
  }

  @Test
  public void capsuleKeepsAllThreeDestinationsAndFeatureAccess() {
    MainActivity a = launch();
    layout(root(a), 390, 844);
    ViewGroup capsule = (ViewGroup) tagged(a, "capsule_navigation");
    assertEquals(3, capsule.getChildCount());
    assertTrue(capsule.getWidth() <= 320);
    for (int i = 0; i < capsule.getChildCount(); i++) {
      ViewGroup item = (ViewGroup) capsule.getChildAt(i);
      TextView label = (TextView) item.getChildAt(item.getChildCount() - 1);
      assertEquals(Gravity.CENTER_HORIZONTAL, label.getGravity() & Gravity.HORIZONTAL_GRAVITY_MASK);
    }
    assertNotNull(tagged(a, "focus_primary"));
    assertEquals("Start focus", ((TextView) tagged(a, "focus_primary")).getText().toString());
    tagged(a, "nav_plan").performClick();
    assertNotNull(text(root(a), "Your plan"));
    assertNotNull(tagged(a, "edit_day_plan"));
    assertNull(text(root(a), "Adjust day"));
    tagged(a, "nav_life").performClick();
    assertNotNull(text(root(a), "Weekly review"));
    assertNotNull(text(root(a), "Quick inbox"));
    tagged(a, "life_goals").performClick();
    assertNotNull(text(root(a), "+ New goal"));
    a.onBackPressed();
    assertNotNull(tagged(a, "focus_primary"));
    assertFalse(a.isFinishing());
  }

  @Test
  public void changingThemePreservesCompletedWorkAndRuleHistory() {
    Store.edit(
        context,
        d ->
            Engine.logRule(
                d, Engine.array(d, "rules").optJSONObject(0).optString("id"), LocalDate.now()));
    MainActivity a = launch();
    tagged(a, "profile").performClick();
    Dialog profile = ShadowDialog.getLatestDialog();
    text(profile.getWindow().getDecorView(), "Appearance").performClick();
    Dialog appearance = ShadowDialog.getLatestDialog();
    assertNotNull(appearance.getWindow().getDecorView().findViewWithTag("theme_system"));
    appearance.getWindow().getDecorView().findViewWithTag("theme_light").performClick();
    JSONObject saved = Store.read(context);
    assertEquals("light", saved.optString("theme"));
    assertEquals(1, Engine.essentialCounts(saved, LocalDate.now())[0]);
    assertEquals(1, Engine.array(saved, "ruleLogs").length());
    assertFalse(Appearance.palette(context).dark);
  }

  @Test
  public void widgetsRenderBothThemesAtTheirSupportedSizes() throws Exception {
    for (String theme : new String[] {"dark", "light"}) {
      Store.edit(context, d -> Engine.put(d, "theme", theme));
      for (boolean compact : new boolean[] {false, true}) {
        RemoteViews remote = ForgeWidget.views(context, 51, compact, Store.read(context));
        View view = remote.apply(context, new FrameLayout(context));
        int width = compact ? 184 : 342, height = compact ? 84 : 174;
        layout(view, width, height);
        TextView title = view.findViewById(R.id.widget_title);
        assertFalse(title.getText().toString().isEmpty());
        assertEquals(Appearance.palette(context).text, title.getCurrentTextColor());
        assertTrue(view.findViewById(R.id.widget_primary).getMeasuredWidth() >= 48);
        assertTrue(view.findViewById(R.id.widget_primary).getMeasuredHeight() >= 48);
        screenshot(view, theme + (compact ? "-widget-compact" : "-widget-main"), width, height);
      }
    }
  }

  @Test
  public void sleepWidgetHasSeparatePhoneAppsAndImmediateExit() {
    Store.edit(
        context, d -> Engine.put(d, "sleepManualUntil", System.currentTimeMillis() + 3600000));
    View widget =
        ForgeWidget.views(context, 52, false, Store.read(context))
            .apply(context, new FrameLayout(context));
    layout(widget, 342, 174);
    assertEquals(View.VISIBLE, widget.findViewById(R.id.widget_exit).getVisibility());
    assertEquals(View.VISIBLE, widget.findViewById(R.id.widget_sleep_actions).getVisibility());
    assertNotNull(widget.findViewById(R.id.widget_phone));
    assertNotNull(widget.findViewById(R.id.widget_apps));
  }

  @Test
  public void sleepLauncherUsesCompactIconsAndImmediateEmergencyExit() throws Exception {
    Store.edit(
        context, d -> Engine.put(d, "sleepManualUntil", System.currentTimeMillis() + 3600000));
    ActivityController<SleepActivity> c = Robolectric.buildActivity(SleepActivity.class).setup();
    SleepActivity a = c.get();
    try {
      layout(root(a), 390, 844);
      assertTrue(((TextView) tagged(a, "sleep_clock")).getTextSize() <= 44);
      screenshot(root(a), "dark-sleep", 390, 844);
      tagged(a, "emergency_exit").performClick();
      assertTrue(Engine.bypass(Store.read(context), System.currentTimeMillis()));
      assertTrue(a.isFinishing());
    } finally {
      c.pause().stop().destroy();
    }
  }

  @Test
  public void captureActualMainScreensInBothThemes() throws Exception {
    for (String theme : new String[] {"dark", "light"}) {
      Store.edit(context, d -> Engine.put(d, "theme", theme));
      MainActivity a = launch();
      for (String tab : new String[] {"today", "plan", "life"}) {
        tagged(a, "nav_" + tab).performClick();
        screenshot(root(a), theme + "-" + tab, 390, 844);
      }
      controller.pause().stop().destroy();
      controller = null;
    }
  }
}
