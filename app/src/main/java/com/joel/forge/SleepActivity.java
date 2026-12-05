package com.joel.forge;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.json.*;

/** Distraction-free allowed-app launcher. Calling is never intercepted. */
public class SleepActivity extends Activity {
  private final Handler handler = new Handler(Looper.getMainLooper());
  private TextView clock, date;
  private String reason = "Sleep Mode";
  private boolean preview, renderedDark;
  private final Runnable tick =
      new Runnable() {
        public void run() {
          update();
          handler.postDelayed(this, 1000);
        }
      };

  @Override
  public void onCreate(Bundle saved) {
    Appearance.apply(this);
    super.onCreate(saved);
    readIntent();
    render();
  }

  private void readIntent() {
    reason = getIntent().getStringExtra("reason");
    if (reason == null) reason = "Sleep Mode";
    preview = getIntent().getBooleanExtra("preview", false);
  }

  @Override
  protected void onNewIntent(Intent i) {
    super.onNewIntent(i);
    setIntent(i);
    readIntent();
    render();
  }

  @Override
  protected void onResume() {
    super.onResume();
    if (renderedDark != Appearance.palette(this).dark) {
      recreate();
      return;
    }
    handler.removeCallbacks(tick);
    handler.post(tick);
  }

  @Override
  protected void onPause() {
    handler.removeCallbacks(tick);
    super.onPause();
  }

  @Override
  protected void onDestroy() {
    handler.removeCallbacksAndMessages(null);
    super.onDestroy();
  }

  private void update() {
    ZonedDateTime now = ZonedDateTime.now();
    JSONObject d = Store.read(this);
    if (clock != null)
      clock.setText(now.format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)));
    if (date != null)
      date.setText(now.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)));
    if (preview) return;
    boolean active =
        "Sleep Mode".equals(reason)
            ? Engine.sleeping(d, now)
            : "Focus Mode".equals(reason)
                ? Engine.object(d, "focus").optBoolean("running")
                : !Apps.restriction(
                        this,
                        d,
                        getIntent().getStringExtra("blocked") == null
                            ? ""
                            : getIntent().getStringExtra("blocked"))
                    .isEmpty();
    if (Engine.bypass(d, System.currentTimeMillis()) || !active) finish();
  }

  private void render() {
    JSONObject d = Store.read(this);
    Ui.use(Appearance.palette(this));
    renderedDark = Ui.DARK;
    LinearLayout root = Ui.col(this);
    root.setBackground(Ui.ambient(this));
    setContentView(root);
    Ui.insets(this, root);
    ScrollView scroll = new ScrollView(this);
    scroll.setFillViewport(true);
    scroll.setVerticalScrollBarEnabled(false);
    LinearLayout body = Ui.col(this);
    Ui.pad(body, 24, 10, 24, 16);
    scroll.addView(body);
    root.addView(scroll, new LinearLayout.LayoutParams(-1, -1));
    LinearLayout top = Ui.row(this);
    top.addView(Ui.icon(this, "moon", 20, Ui.MINT));
    TextView mode = Ui.bold(this, "  " + reason, 14, Ui.TEXT);
    Ui.grow(top, mode);
    TextView exit =
        Ui.button(
            this,
            "Emergency Exit",
            false,
            () -> {
              if (!preview) {
                Store.edit(this, x -> Engine.emergency(x, System.currentTimeMillis()));
                Scheduler.emergencyNotice(this);
              }
              finish();
            });
    exit.setTag("emergency_exit");
    exit.setTextSize(12);
    exit.setTextColor(Ui.RED);
    exit.setBackground(Ui.bg(android.graphics.Color.TRANSPARENT, Ui.RED, 12, this));
    top.addView(exit);
    body.addView(top);
    Ui.space(body, 44);
    clock = Ui.bold(this, "", 42, Ui.TEXT);
    clock.setGravity(Gravity.CENTER);
    clock.setSingleLine(true);
    clock.setAutoSizeTextTypeUniformWithConfiguration(
        28, 44, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
    clock.setTag("sleep_clock");
    body.addView(clock, new LinearLayout.LayoutParams(-1, Ui.dp(this, 64)));
    date = Ui.text(this, "", 14, Ui.MUTED);
    date.setGravity(Gravity.CENTER);
    body.addView(date);
    Ui.space(body, 18);
    long[] window = Engine.sleepWindow(d, ZonedDateTime.now());
    String end =
        window == null ? Engine.time(d.optInt("sleepEnd")) : MainActivity.epochTime(window[1]);
    TextView until =
        Ui.text(
            this,
            "Sleep Mode".equals(reason)
                ? "Until " + end
                : "Focus Mode".equals(reason) ? "One activity at a time" : "Daily allowance used",
            12,
            Ui.MINT);
    until.setGravity(Gravity.CENTER);
    LinearLayout pill = Ui.row(this);
    pill.setGravity(Gravity.CENTER);
    until.setBackground(Ui.bg(Ui.DARK ? 0x333F468A : 0xFFE5E6FC, 0, 20, this));
    Ui.pad(until, 16, 8, 16, 8);
    pill.addView(until);
    body.addView(pill);
    Ui.space(body, 36);
    Ui.label(body, "AVAILABLE APPS");
    Ui.space(body, 10);
    Set<String> allowed = Apps.allowed(this, d, "Focus Mode".equals(reason));
    List<Apps.App> apps = Apps.installed(this), available = new ArrayList<>();
    String dialer = Apps.resolve(this, new Intent(Intent.ACTION_DIAL, Uri.parse("tel:")));
    apps.sort(
        Comparator.<Apps.App>comparingInt(
                a ->
                    a.pkg.equals(dialer)
                        ? 0
                        : a.pkg.equals("com.whatsapp")
                            ? 1
                            : a.pkg.equals("com.spotify.music") ? 2 : 3)
            .thenComparing(a -> a.label));
    for (Apps.App a : apps)
      if (allowed.contains(a.pkg)
          && !a.pkg.contains("settings")
          && !a.pkg.contains("permission")
          && !a.pkg.contains("packageinstaller")) available.add(a);
    if (available.stream().noneMatch(a -> a.pkg.equals(dialer))) {
      body.addView(Ui.button(this, "Phone · full calling access", false, () -> Apps.phone(this)));
      Ui.space(body, 12);
    }
    for (int i = 0; i < available.size(); i += 3) {
      LinearLayout row = Ui.row(this);
      row.setGravity(Gravity.TOP);
      for (int j = 0; j < 3; j++) {
        int index = i + j;
        LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(0, -2, 1);
        if (index >= available.size()) {
          row.addView(new View(this), cell);
          continue;
        }
        Apps.App a = available.get(index);
        LinearLayout shortcut = Ui.col(this);
        shortcut.setGravity(Gravity.CENTER);
        Ui.pad(shortcut, 3, 8, 3, 8);
        shortcut.setMinimumHeight(Ui.dp(this, 84));
        FrameLayout plate = new FrameLayout(this);
        plate.setBackground(Ui.bg(Ui.DARK ? 0x553A405B : 0x99E1E2F4, 0, 28, this));
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(a.icon);
        plate.addView(
            icon, new FrameLayout.LayoutParams(Ui.dp(this, 32), Ui.dp(this, 32), Gravity.CENTER));
        shortcut.addView(plate, new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48)));
        Ui.space(shortcut, 7);
        TextView label = Ui.text(this, a.label, 12, Ui.TEXT);
        label.setGravity(Gravity.CENTER);
        label.setMaxLines(2);
        label.setEllipsize(android.text.TextUtils.TruncateAt.END);
        shortcut.addView(label);
        shortcut.setContentDescription("Open " + a.label);
        shortcut.setOnClickListener(v -> Apps.open(this, a.pkg));
        row.addView(shortcut, cell);
      }
      body.addView(row);
      Ui.space(body, 6);
    }
    Ui.space(body, 26);
    TextView calls = Ui.text(this, "Calls are always available.", 12, Ui.MUTED);
    calls.setGravity(Gravity.CENTER);
    body.addView(calls);
    if (!Apps.guardEnabled(this)) {
      Ui.space(body, 16);
      body.addView(
          Ui.text(
              this,
              "App restrictions are off. Enable App guard in Settings to activate them.",
              12,
              Ui.RED));
    }
    if (preview) body.addView(Ui.action(this, "Close preview", this::finish));
    Ui.space(body, 16);
    TextView manage =
        Ui.action(
            this,
            "Sleep settings",
            () ->
                startActivity(
                    new Intent(this, ManageActivity.class)
                        .putExtra("manage", true)
                        .putExtra("route", "settings")));
    manage.setTextColor(Ui.MUTED);
    body.addView(manage);
    update();
  }
}
