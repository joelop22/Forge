package com.joel.forge;

import static org.junit.Assert.*;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.util.*;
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
public class ReliabilityUiTest {
  public static class RecordingGuard extends GuardService {
    final List<Intent> started = new ArrayList<>();

    @Override
    public void startActivity(Intent i) {
      started.add(i);
    }
  }

  @Test
  public void allowedAppSwitchIsNotInterruptedAgainAfterTwelveSeconds() {
    Store.edit(
        context, d -> Engine.put(d, "sleepManualUntil", System.currentTimeMillis() + 3600000));
    org.robolectric.android.controller.ServiceController<RecordingGuard> c =
        Robolectric.buildService(RecordingGuard.class).create();
    RecordingGuard service = c.get();
    try {
      Shadows.shadowOf(service.getSystemService(PowerManager.class)).setIsInteractive(true);
      service.onServiceConnected();
      Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(2));
      android.view.accessibility.AccessibilityEvent blocked =
          android.view.accessibility.AccessibilityEvent.obtain(
              android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED);
      blocked.setPackageName("social.blocked");
      blocked.setFullScreen(true);
      service.onAccessibilityEvent(blocked);
      Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(250));
      assertEquals(1, service.started.size());
      android.view.accessibility.AccessibilityEvent allowed =
          android.view.accessibility.AccessibilityEvent.obtain(
              android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED);
      allowed.setPackageName("com.spotify.music");
      allowed.setFullScreen(true);
      service.onAccessibilityEvent(allowed);
      Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(12));
      assertEquals(1, service.started.size());
    } finally {
      c.destroy();
    }
  }

  Application context;
  ActivityController<? extends Activity> controller;

  @Before
  public void seed() {
    context = RuntimeEnvironment.getApplication();
    context.getSharedPreferences("forge", 0).edit().clear().commit();
    context.getSharedPreferences("forge_alarms", 0).edit().clear().commit();
    JSONObject d = Engine.defaults();
    Schedules.migrate(d);
    Engine.put(d, "onboarded", true);
    Engine.put(d, "theme", "dark");
    Store.replace(context, d);
  }

  @After
  public void close() {
    if (controller != null) controller.pause().stop().destroy();
  }

  MainActivity main() {
    ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup();
    controller = c;
    return c.get();
  }

  View dialog() {
    List<Dialog> list = ShadowDialog.getShownDialogs();
    for (int i = list.size() - 1; i >= 0; i--)
      if (list.get(i).isShowing()) return list.get(i).getWindow().getDecorView();
    throw new AssertionError("No dialog");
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

  JSONObject registered() {
    return Scheduler.read(context.getSharedPreferences("forge_alarms", 0), "scheduled");
  }

  void sleep() {
    Store.edit(
        context,
        d -> {
          Engine.put(d, "sleepEnabled", true);
          Engine.put(d, "sleepStart", 1350);
          Engine.put(d, "sleepEnd", 420);
        });
  }

  void snapshot(View v, String name) {
    v.measure(
        View.MeasureSpec.makeMeasureSpec(390, View.MeasureSpec.EXACTLY),
        View.MeasureSpec.makeMeasureSpec(740, View.MeasureSpec.EXACTLY));
    v.layout(0, 0, 390, 740);
    android.graphics.Bitmap b =
        android.graphics.Bitmap.createBitmap(390, 740, android.graphics.Bitmap.Config.ARGB_8888);
    v.draw(new android.graphics.Canvas(b));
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
  public void simplifiedSettingsHaveFiveGroupsWithoutPermissionClutter() {
    MainActivity a = main();
    SettingsUi.open(a);
    View v = dialog();
    for (String name :
        new String[] {"Schedules", "Meals", "Sleep & allowed apps", "Reminders", "Appearance"})
      assertNotNull(v.findViewWithTag("settings_" + name));
    assertNotNull(v.findViewWithTag("timing_status"));
    assertNotNull(text(v, "Advanced"));
    assertNull(text(v, "Restrict apps during focus sessions"));
    assertNull(text(v, "Export backup"));
    snapshot(v, "v15-settings-dark");
  }

  @Test
  public void lightSettingsKeepTheSameSimpleNavigation() {
    Store.edit(context, d -> Engine.put(d, "theme", "light"));
    MainActivity a = main();
    SettingsUi.open(a);
    snapshot(dialog(), "v15-settings-light");
    assertNotNull(dialog().findViewWithTag("settings_Sleep & allowed apps"));
  }

  @Test
  public void managementStaysUsableDuringSleepWithoutEmergencyExit() {
    Store.edit(
        context, d -> Engine.put(d, "sleepManualUntil", System.currentTimeMillis() + 3600000));
    ActivityController<ManageActivity> c = Robolectric.buildActivity(ManageActivity.class).setup();
    controller = c;
    ManageActivity a = c.get();
    assertNotNull(dialog().findViewWithTag("settings_Schedules"));
    Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(12));
    assertNull(Shadows.shadowOf(a).getNextStartedActivity());
    assertFalse(Engine.bypass(Store.read(a), System.currentTimeMillis()));
    assertTrue(Engine.sleeping(Store.read(a), ZonedDateTime.now()));
  }

  @Test
  public void allowedSleepAppWinsOverFocusAndDailyRestrictions() {
    JSONObject d = Store.read(context);
    Engine.put(d, "sleepManualUntil", System.currentTimeMillis() + 3600000);
    Engine.put(d, "focusBlock", true);
    Engine.put(d, "focus", Engine.obj("running", true));
    Engine.put(d, "focusAllowed", new JSONArray());
    assertEquals("", Apps.restriction(context, d, "com.whatsapp"));
    assertEquals("Sleep Mode", Apps.restriction(context, d, "social.blocked"));
  }

  @Test
  public void activeKeyboardIsAlwaysExempt() {
    Settings.Secure.putString(
        context.getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD, "keyboard.pkg/.Ime");
    assertTrue(Apps.critical(context).contains("keyboard.pkg"));
  }

  @Test
  public void wakeAndBedtimeUseIndependentPendingIntents() {
    sleep();
    JSONObject alarms = registered();
    String wake = null, bed = null;
    for (String k : Engine.keys(alarms)) {
      if (k.startsWith("wake:")) wake = k;
      if (k.startsWith("sleep:")) bed = k;
    }
    assertNotNull(wake);
    assertNotNull(bed);
    assertNotEquals(
        Scheduler.pending(context, wake, alarms.optJSONObject(wake)),
        Scheduler.pending(context, bed, alarms.optJSONObject(bed)));
  }

  @Test
  public void changingWakeTimeRejectsPreviouslyRegisteredDelivery() {
    sleep();
    JSONObject old = registered();
    String key = Engine.keys(old).stream().filter(k -> k.startsWith("wake:")).findFirst().get();
    JSONObject e = old.optJSONObject(key);
    Store.edit(context, d -> Engine.put(d, "sleepEnd", 480));
    Intent stale = Shadows.shadowOf(Scheduler.pending(context, key, e)).getSavedIntent();
    assertNull(Scheduler.consume(context, stale, e.optLong("at")));
    assertNotEquals(e.optLong("at"), registered().optJSONObject(key).optLong("at"));
  }

  @Test
  public void lateWakeBroadcastDoesNotPostFalseWakeNotification() {
    long at = System.currentTimeMillis() - 4 * 3600000L;
    JSONObject e = Engine.obj("key", "wake:old", "type", "wake", "title", "Old wake", "at", at);
    context
        .getSharedPreferences("forge_alarms", 0)
        .edit()
        .putString("scheduled", Engine.obj("wake:old", e).toString())
        .commit();
    Intent i = Shadows.shadowOf(Scheduler.pending(context, "wake:old", e)).getSavedIntent();
    new ScheduleReceiver().onReceive(context, i);
    assertEquals(
        0, context.getSystemService(NotificationManager.class).getActiveNotifications().length);
  }

  @Test
  public void thirtySecondTestSurvivesUnrelatedScheduleRefresh() {
    long before = System.currentTimeMillis();
    Scheduler.test(context);
    long after = System.currentTimeMillis();
    long at = registered().optJSONObject("test").optLong("at");
    Scheduler.schedule(context);
    assertEquals(at, registered().optJSONObject("test").optLong("at"));
    assertTrue(at >= before + 30000 && at <= after + 30000);
  }

  @Test
  public void deliveredTestIsAcceptedOnlyOnce() {
    Scheduler.test(context);
    JSONObject e = registered().optJSONObject("test");
    Intent i = Shadows.shadowOf(Scheduler.pending(context, "test", e)).getSavedIntent();
    assertNotNull(Scheduler.consume(context, i, e.optLong("at")));
    assertNull(Scheduler.consume(context, i, e.optLong("at")));
    assertEquals(
        e.optLong("at"),
        context.getSharedPreferences("forge_alarms", 0).getLong("testDeliveredAt", 0));
  }

  @Test
  public void clockChangeRebuildsRegistryForPhoneTimezone() {
    sleep();
    new ScheduleReceiver().onReceive(context, new Intent(Intent.ACTION_TIMEZONE_CHANGED));
    assertEquals(
        ZoneId.systemDefault().getId(),
        context.getSharedPreferences("forge_alarms", 0).getString("zone", ""));
    assertTrue(registered().length() > 1);
  }

  @Test
  public void homeRoutesDirectlyToSleepWhenActive() {
    Store.edit(
        context, d -> Engine.put(d, "sleepManualUntil", System.currentTimeMillis() + 3600000));
    ActivityController<HomeActivity> c = Robolectric.buildActivity(HomeActivity.class).setup();
    controller = c;
    Intent i = Shadows.shadowOf(c.get()).getNextStartedActivity();
    assertNotNull(i);
    assertEquals(SleepActivity.class.getName(), i.getComponent().getClassName());
  }

  @Test
  public void homeUsesChosenLauncherWhenSleepIsOff() {
    Intent query = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
    ResolveInfo r = new ResolveInfo();
    r.activityInfo = new ActivityInfo();
    r.activityInfo.packageName = "usual.launcher";
    r.activityInfo.name = "usual.launcher.Home";
    r.activityInfo.enabled = true;
    r.activityInfo.exported = true;
    r.activityInfo.applicationInfo = new ApplicationInfo();
    r.activityInfo.applicationInfo.packageName = "usual.launcher";
    Shadows.shadowOf(context.getPackageManager()).addResolveInfoForIntent(query, r);
    Store.edit(context, d -> Engine.put(d, "usualHome", "usual.launcher"));
    ActivityController<HomeActivity> c = Robolectric.buildActivity(HomeActivity.class).setup();
    controller = c;
    Intent i = Shadows.shadowOf(c.get()).getNextStartedActivity();
    assertNotNull(i);
    assertEquals("usual.launcher", i.getComponent().getPackageName());
  }

  @Test
  public void homeSetupDoesNotSilentlySelectDefault() {
    MainActivity a = main();
    boolean before = HomeMode.isDefault(a);
    HomeMode.settings(a);
    assertEquals(before, HomeMode.isDefault(a));
    assertNotNull(text(dialog(), "Choose FORGE as Home"));
    assertNull(Shadows.shadowOf(a).getNextStartedActivity());
  }
}
