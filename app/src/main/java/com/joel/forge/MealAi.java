package com.joel.forge;

import android.app.Activity;
import android.content.Context;
import com.google.common.util.concurrent.*;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.ai.FirebaseAI;
import com.google.firebase.ai.GenerativeModel;
import com.google.firebase.ai.java.GenerativeModelFutures;
import com.google.firebase.ai.type.*;
import com.google.firebase.appcheck.FirebaseAppCheck;
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import org.json.*;

/** Lazy, user-triggered Firebase AI requests. App Check is installed before the model is used. */
final class MealAi {
  static final String MODEL = "gemini-3.5-flash-lite";
  static final String APP_NAME = "FORGE_MEALS";

  interface Service {
    ListenableFuture<String> generate(Context context, String prompt, int days) throws Exception;
  }

  static Service service = MealAi::firebaseGenerate;
  private static FirebaseApp firebase;
  private static final Map<Activity, Job> JOBS = new WeakHashMap<>();
  private static final ScheduledExecutorService TIMER =
      Executors.newSingleThreadScheduledExecutor(
          r -> {
            Thread t = new Thread(r, "forge-ai-timeout");
            t.setDaemon(true);
            return t;
          });

  private static final class Job {
    ListenableFuture<String> future;
    final Runnable cleanup;

    Job(Runnable cleanup) {
      this.cleanup = cleanup;
    }
  }

  static boolean running(Activity a) {
    return JOBS.containsKey(a);
  }

  static void cancel(Activity a) {
    Job job = JOBS.remove(a);
    if (job != null) {
      if (job.future != null) job.future.cancel(true);
      job.cleanup.run();
    }
  }

  static void generate(
      Activity activity,
      JSONObject preferences,
      LocalDate from,
      int days,
      Runnable cleanup,
      Consumer<JSONArray> success,
      Consumer<String> failure) {
    if (days != 1 && days != 7) throw new IllegalArgumentException("Choose one or seven days.");
    if (running(activity)) {
      cleanup.run();
      return;
    }
    JSONObject snapshot = Engine.copy(preferences);
    Job job = new Job(cleanup);
    JOBS.put(activity, job);
    try {
      ListenableFuture<String> raw =
          service.generate(
              activity.getApplicationContext(), Meals.aiRequest(snapshot, from, days), days);
      job.future = Futures.withTimeout(raw, 75, TimeUnit.SECONDS, TIMER);
      Futures.addCallback(
          job.future,
          new FutureCallback<String>() {
            public void onSuccess(String response) {
              if (JOBS.get(activity) != job) return;
              JOBS.remove(activity);
              cleanup.run();
              if (activity.isFinishing() || activity.isDestroyed()) return;
              try {
                JSONArray draft =
                    Meals.parseAi(response == null ? "" : response, snapshot, from, days);
                for (int i = 0; i < draft.length(); i++)
                  for (String slot : Meals.SLOTS)
                    Engine.put(
                        draft.optJSONObject(i).optJSONObject(slot),
                        "source",
                        "Gemini AI · review before saving");
                success.accept(draft);
              } catch (RuntimeException e) {
                failure.accept(
                    "AI returned a meal plan that did not pass validation. Try again or use offline"
                        + " suggestions. Your saved meals have not changed.");
              }
            }

            public void onFailure(Throwable error) {
              if (JOBS.get(activity) != job) return;
              JOBS.remove(activity);
              cleanup.run();
              if (!activity.isFinishing()
                  && !activity.isDestroyed()
                  && !(error instanceof CancellationException)) failure.accept(errorMessage(error));
            }
          },
          activity.getMainExecutor());
    } catch (Exception e) {
      JOBS.remove(activity);
      cleanup.run();
      failure.accept(errorMessage(e));
    }
  }

  private static synchronized FirebaseApp app(Context c) throws IOException {
    if (firebase != null) return firebase;
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    try (InputStream in = c.getResources().openRawResource(R.raw.firebase_client)) {
      byte[] buffer = new byte[2048];
      int read;
      while ((read = in.read(buffer)) != -1) {
        bytes.write(buffer, 0, read);
        if (bytes.size() > 16384) throw new IOException("Invalid client configuration");
      }
    }
    AiConfiguration config =
        AiConfiguration.parse(new String(bytes.toByteArray(), StandardCharsets.UTF_8));
    FirebaseOptions options =
        new FirebaseOptions.Builder()
            .setProjectId(config.projectId)
            .setGcmSenderId(config.projectNumber)
            .setApplicationId(config.appId)
            .setApiKey(config.apiKey)
            .build();
    FirebaseApp created = FirebaseApp.initializeApp(c.getApplicationContext(), options, APP_NAME);
    created.setAutomaticResourceManagementEnabled(true);
    created.setDataCollectionDefaultEnabled(false);
    FirebaseAppCheck.getInstance(created)
        .installAppCheckProviderFactory(PlayIntegrityAppCheckProviderFactory.getInstance());
    FirebaseAppCheck.getInstance(created).setTokenAutoRefreshEnabled(false);
    firebase = created;
    return firebase;
  }

  private static ListenableFuture<String> firebaseGenerate(Context context, String prompt, int days)
      throws IOException {
    GenerationConfig config =
        new GenerationConfig.Builder()
            .setResponseMimeType("application/json")
            .setMaxOutputTokens(days == 1 ? 4096 : 12288)
            .build();
    GenerativeModel model =
        FirebaseAI.getInstance(app(context), GenerativeBackend.googleAI())
            .generativeModel(MODEL, config);
    ListenableFuture<GenerateContentResponse> result =
        GenerativeModelFutures.from(model)
            .generateContent(new Content.Builder().addText(prompt).build());
    return Futures.transform(
        result, GenerateContentResponse::getText, MoreExecutors.directExecutor());
  }

  static String errorMessage(Throwable error) {
    for (Throwable t = error; t != null; t = t.getCause()) {
      String name = t.getClass().getSimpleName().toLowerCase(Locale.ROOT),
          message = String.valueOf(t.getMessage()).toLowerCase(Locale.ROOT);
      if (t instanceof TimeoutException || name.contains("timeout"))
        return "AI took too long. Try again later or use offline suggestions.";
      if (message.contains("429")
          || message.contains("resource_exhausted")
          || message.contains("quota"))
        return "The free AI limit has been reached. Try later or use offline suggestions. Your"
            + " saved plan is unchanged.";
      if (message.contains("app check")
          || message.contains("appcheck")
          || message.contains("integrity")
          || message.contains("403")
          || message.contains("permission_denied"))
        return "Google could not verify this installation for AI. Check your Play Store/Google Play"
            + " services and device certification, then try again. Offline planning still"
            + " works.";
      if (message.contains("not configured"))
        return "This build has no AI configuration. Install your personal configured FORGE APK or"
                   + " use offline suggestions.";
      if (message.contains("api_key") || message.contains("api key"))
        return "Google rejected the Firebase app configuration. Use offline suggestions and report"
            + " this error.";
      if (message.contains("404")
          || message.contains("not_found")
          || message.contains("model") && message.contains("not supported"))
        return "The configured AI model is unavailable. Use offline suggestions until FORGE is"
            + " updated.";
      if (t instanceof IOException || name.contains("network") || name.contains("connect"))
        return "Could not reach AI. Check your internet connection or use offline suggestions.";
    }
    return "AI could not generate a plan. Try again later or use offline suggestions. Your saved"
        + " meals are unchanged.";
  }
}
