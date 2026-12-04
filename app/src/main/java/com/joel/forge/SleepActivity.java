package com.joel.forge;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.Typeface;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.json.*;

public class SleepActivity extends Activity {
  private final Handler handler = new Handler(Looper.getMainLooper());
  private TextView clock, date, until;
  private String reason = "Sleep Mode";
  private boolean preview;
  private final Runnable tick =
      new Runnable() {
        public void run() {
          update();
          handler.postDelayed(this, 1000);
        }
      };

  @Override
  public void onCreate(Bundle state) {
    super.onCreate(state);
    readIntent();
    render();
  }

  private void readIntent() {
    reason = getIntent().getStringExtra("reason");
    if (reason == null) reason = "Sleep Mode";
    preview = getIntent().getBooleanExtra("preview", false);
  }

  @Override
  protected void onNewIntent(Intent intent) {
    super.onNewIntent(intent);
    setIntent(intent);
    readIntent();
    render();
  }

  @Override
  protected void onResume() {
    super.onResume();
    handler.removeCallbacks(tick);
    handler.post(tick);
  }

  @Override
  protected void onPause() {
    handler.removeCallbacks(tick);
    super.onPause();
  }

  private void update() {
    ZonedDateTime now = ZonedDateTime.now();
    JSONObject d = Store.read(this);
    if (clock != null)
      clock.setText(now.format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)));
    if (date != null)
      date.setText(now.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)));
    if (!preview) {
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
      if (Engine.bypass(d, System.currentTimeMillis()) || !active) {
        finish();
        return;
      }
    }
  }

  private void render() {
    JSONObject d = Store.read(this);
    LinearLayout shell = Ui.col(this);
    shell.setBackgroundColor(Ui.BG);
    setContentView(shell);
    Ui.insets(this, shell);
    ScrollView scroll = new ScrollView(this);
    scroll.setFillViewport(true);
    LinearLayout body = Ui.col(this);
    Ui.pad(body, 24, 12, 24, 20);
    scroll.addView(body);
    shell.addView(scroll, new LinearLayout.LayoutParams(-1, -1));
    LinearLayout header = Ui.row(this);
    LinearLayout label = Ui.row(this);
    label.addView(Ui.icon(this, "moon", 18, Ui.MINT));
    TextView mode = Ui.bold(this, reason.toUpperCase(Locale.ENGLISH), 11, Ui.MINT);
    Ui.pad(mode, 8, 0, 0, 0);
    label.addView(mode);
    Ui.grow(header, label);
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
    exit.setTextColor(Ui.RED);
    exit.setTextSize(12);
    header.addView(exit);
    body.addView(header);
    Ui.space(body, 36);
    clock = Ui.bold(this, "", 48, Ui.TEXT);
    clock.setGravity(Gravity.CENTER);
    clock.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
    body.addView(clock);
    date = Ui.text(this, "", 14, Ui.MUTED);
    date.setGravity(Gravity.CENTER);
    body.addView(date);
    Ui.space(body, 12);
    long[] window = Engine.sleepWindow(d, ZonedDateTime.now());
    String end =
        window == null
            ? Engine.time(d.optInt("sleepEnd"))
            : Instant.ofEpochMilli(window[1])
                .atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH));
    until =
        Ui.text(
            this,
            "Sleep Mode".equals(reason)
                ? "Until " + end
                : "Focus Mode".equals(reason)
                    ? "Stay with your current activity"
                    : "Your selected daily allowance is used",
            13,
            Ui.MINT);
    until.setGravity(Gravity.CENTER);
    body.addView(until);
    Ui.space(body, 32);
    Ui.label(body, "AVAILABLE APPS");
    Set<String> allowed = Apps.allowed(this, d, "Focus Mode".equals(reason));
    List<Apps.App> all = Apps.installed(this), list = new ArrayList<>();
    String dialer =
        Apps.resolve(this, new Intent(Intent.ACTION_DIAL, android.net.Uri.parse("tel:")));
    all.sort(
        Comparator.<Apps.App>comparingInt(
                a ->
                    a.pkg.equals(dialer)
                        ? 0
                        : a.pkg.equals("com.whatsapp")
                            ? 1
                            : a.pkg.equals("com.spotify.music") ? 2 : 3)
            .thenComparing(a -> a.label));
    for (Apps.App a : all)
      if (allowed.contains(a.pkg)
          && !a.pkg.contains("settings")
          && !a.pkg.contains("permission")
          && !a.pkg.contains("packageinstaller")) list.add(a);
    if (list.stream().noneMatch(a -> a.pkg.equals(dialer))) {
      LinearLayout phone = Ui.row(this);
      phone.addView(Ui.icon(this, "phone", 24, Ui.MINT));
      Ui.grow(phone, Ui.button(this, "Phone · full calling access", false, () -> Apps.phone(this)));
      body.addView(phone);
      Ui.space(body, 12);
    }
    for (int i = 0; i < list.size(); i += 3) {
      LinearLayout row = Ui.row(this);
      row.setGravity(Gravity.TOP);
      for (int col = 0; col < 3; col++) {
        int index = i + col;
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, Ui.dp(this, 92), 1);
        if (col > 0) p.leftMargin = Ui.dp(this, 10);
        if (index >= list.size()) {
          row.addView(new View(this), p);
          continue;
        }
        Apps.App a = list.get(index);
        LinearLayout tile = Ui.col(this);
        tile.setGravity(Gravity.CENTER);
        tile.setBackground(Ui.bg(Ui.CARD, Ui.LINE, 12, this));
        Ui.pad(tile, 4, 10, 4, 8);
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(a.icon);
        tile.addView(icon, new LinearLayout.LayoutParams(Ui.dp(this, 36), Ui.dp(this, 36)));
        Ui.space(tile, 6);
        TextView name = Ui.text(this, a.label, 12, Ui.TEXT);
        name.setGravity(Gravity.CENTER);
        name.setMaxLines(1);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tile.addView(name);
        tile.setContentDescription("Open " + a.label);
        tile.setOnClickListener(v -> Apps.open(this, a.pkg));
        row.addView(tile, p);
      }
      body.addView(row);
      Ui.space(body, 10);
    }
    Ui.space(body, 14);
    TextView calls = Ui.text(this, "Calls are always available.", 12, Ui.MUTED);
    calls.setGravity(Gravity.CENTER);
    body.addView(calls);
    if (!Apps.guardEnabled(this)) {
      Ui.space(body, 16);
      TextView note =
          Ui.text(
              this,
              "Preview only: enable the app guard in Settings to restrict other apps.",
              13,
              Ui.RED);
      body.addView(note);
    }
    if (preview) {
      Ui.space(body, 12);
      body.addView(Ui.action(this, "Close preview", this::finish));
    }
    Ui.space(body, 24);
    TextView settings =
        Ui.action(
            this,
            "Manage Sleep Mode",
            () ->
                startActivity(
                    new Intent(this, MainActivity.class)
                        .putExtra("manage", true)
                        .putExtra("route", "settings")));
    settings.setTextColor(Ui.MUTED);
    body.addView(settings);
    update();
  }
}
