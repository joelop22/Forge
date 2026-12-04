package com.joel.forge;

import static org.junit.Assert.*;

import android.app.*;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import com.google.common.util.concurrent.*;
import com.google.firebase.FirebaseApp;
import java.time.*;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.*;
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
public class MealAiTest {
  Application context;
  ActivityController<MainActivity> controller;
  MealAi.Service original;

  @Before
  public void setup() {
    context = RuntimeEnvironment.getApplication();
    context.getSharedPreferences("forge", 0).edit().clear().commit();
    JSONObject d = Engine.defaults();
    Engine.put(d, "onboarded", true);
    Engine.put(d, "theme", "dark");
    Store.replace(context, d);
    original = MealAi.service;
  }

  @After
  public void close() {
    if (controller != null) controller.pause().stop().destroy();
    MealAi.service = original;
  }

  MainActivity launch() {
    controller = Robolectric.buildActivity(MainActivity.class).setup();
    return controller.get();
  }

  String response(LocalDate date, String ingredient) {
    JSONObject day = Engine.obj("date", date.toString());
    for (String slot : Meals.SLOTS)
      Engine.put(
          day,
          slot,
          Engine.obj(
              "title",
              "Vegetable rice & lentils",
              "ingredients",
              new JSONArray().put(ingredient),
              "minutes",
              20));
    return Engine.obj("days", new JSONArray().put(day)).toString();
  }

  View text(View view, String s) {
    if (view instanceof TextView && s.contentEquals(((TextView) view).getText())) return view;
    if (view instanceof ViewGroup)
      for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) {
        View match = text(((ViewGroup) view).getChildAt(i), s);
        if (match != null) return match;
      }
    return null;
  }

  @Test
  public void offlineLaunchDoesNotInitializeFirebase() {
    launch();
    assertTrue(FirebaseApp.getApps(context).isEmpty());
  }

  @Test
  public void publicBuildHasNoLiveFirebaseConfiguration() throws Exception {
    try (java.io.InputStream in = context.getResources().openRawResource(R.raw.firebase_client)) {
      java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
      byte[] buffer = new byte[1024];
      int n;
      while ((n = in.read(buffer)) != -1) bytes.write(buffer, 0, n);
      JSONObject config = new JSONObject(bytes.toString("UTF-8"));
      assertFalse(config.optBoolean("configured", true));
      assertFalse(config.has("apiKey"));
      assertFalse(config.has("projectId"));
    }
  }

  @Test
  public void successfulGenerationReturnsDraftWithoutChangingPlan() {
    MainActivity a = launch();
    String before = Store.read(a).toString();
    MealAi.service = (c, p, d) -> Futures.immediateFuture(response(LocalDate.now(), "rice"));
    AtomicReference<JSONArray> draft = new AtomicReference<>();
    AtomicReference<String> error = new AtomicReference<>();
    MealAi.generate(a, new JSONObject(), LocalDate.now(), 1, () -> {}, draft::set, error::set);
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    assertNull(error.get());
    assertNotNull(draft.get());
    assertEquals(before, Store.read(a).toString());
    assertNull(Meals.saved(Store.read(a), LocalDate.now(), "Lunch"));
    assertFalse(MealAi.running(a));
  }

  @Test
  public void malformedOrWrongDateOutputDoesNotWriteSavedMeals() {
    MainActivity a = launch();
    MealAi.service =
        (c, p, d) -> Futures.immediateFuture(response(LocalDate.now().plusDays(2), "rice"));
    AtomicReference<String> error = new AtomicReference<>();
    MealAi.generate(
        a,
        new JSONObject(),
        LocalDate.now(),
        1,
        () -> {},
        x -> fail("Wrong dates accepted"),
        error::set);
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    assertNotNull(error.get());
    assertNull(Meals.saved(Store.read(a), LocalDate.now(), "Lunch"));
  }

  @Test
  public void exclusionsStayLocalAndInvalidMealsAreRejected() {
    MainActivity a = launch();
    JSONObject prefs = Engine.obj("exclude", "peanuts", "name", "Joel");
    AtomicReference<String> sent = new AtomicReference<>(), error = new AtomicReference<>();
    MealAi.service =
        (c, p, d) -> {
          sent.set(p);
          return Futures.immediateFuture(response(LocalDate.now(), "peanuts"));
        };
    MealAi.generate(
        a, prefs, LocalDate.now(), 1, () -> {}, x -> fail("Excluded meal accepted"), error::set);
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    assertFalse(sent.get().contains("peanuts"));
    assertFalse(sent.get().contains("Joel"));
    assertNotNull(error.get());
  }

  @Test
  public void cancelStopsRequestAndSuppressesLateResult() {
    MainActivity a = launch();
    SettableFuture<String> pending = SettableFuture.create();
    MealAi.service = (c, p, d) -> pending;
    AtomicBoolean shown = new AtomicBoolean();
    MealAi.generate(
        a,
        new JSONObject(),
        LocalDate.now(),
        1,
        () -> {},
        x -> shown.set(true),
        x -> shown.set(true));
    MealAi.cancel(a);
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    assertTrue(pending.isCancelled());
    assertFalse(shown.get());
    assertFalse(MealAi.running(a));
  }

  @Test
  public void activityDestructionCancelsPendingRequest() {
    MainActivity a = launch();
    SettableFuture<String> pending = SettableFuture.create();
    MealAi.service = (c, p, d) -> pending;
    MealAi.generate(
        a,
        new JSONObject(),
        LocalDate.now(),
        1,
        () -> {},
        x -> fail("Destroyed activity received response"),
        x -> fail("Destroyed activity received error"));
    controller.pause().stop().destroy();
    controller = null;
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    assertTrue(pending.isCancelled());
  }

  @Test
  public void quotaAndVerificationErrorsAreReadableWithoutLeakingRawMessages() {
    assertTrue(
        MealAi.errorMessage(
                new IllegalStateException("429 RESOURCE_EXHAUSTED private-key-should-not-appear"))
            .contains("free AI limit"));
    assertFalse(
        MealAi.errorMessage(new IllegalStateException("403 appcheck private-key-should-not-appear"))
            .contains("private-key"));
    assertTrue(MealAi.errorMessage(new TimeoutException()).contains("too long"));
  }

  @Test
  public void generateButtonLeadsToPreviewAndRequiresExplicitSave() {
    MainActivity a = launch();
    MealAi.service = (c, p, d) -> Futures.immediateFuture(response(LocalDate.now(), "rice"));
    MealUi.ai(a, LocalDate.now());
    Dialog options = ShadowDialog.getLatestDialog();
    View generate = options.getWindow().getDecorView().findViewWithTag("generate_ai_meals");
    assertNotNull(generate);
    generate.performClick();
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    Dialog preview = ShadowDialog.getLatestDialog();
    View save = text(preview.getWindow().getDecorView(), "Save meal plan");
    assertNotNull(save);
    assertNull(Meals.saved(Store.read(a), LocalDate.now(), "Breakfast"));
    save.performClick();
    assertNotNull(Meals.saved(Store.read(a), LocalDate.now(), "Breakfast"));
    assertTrue(Engine.tasks(Store.read(a), LocalDate.now()).isEmpty());
  }
}
