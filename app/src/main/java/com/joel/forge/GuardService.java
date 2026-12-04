package com.joel.forge;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.*;
import android.os.*;
import android.view.accessibility.AccessibilityEvent;
import java.time.ZonedDateTime;
import org.json.JSONObject;

/** Opt-in, package events only. Does not retrieve screen content or interfere with calls. */
public class GuardService extends AccessibilityService {
  private final Handler handler = new Handler(Looper.getMainLooper());
  private String foreground = "";
  private long lastLaunch;
  private boolean wasSleeping;
  private final Runnable tick =
      new Runnable() {
        public void run() {
          check();
          handler.postDelayed(this, 4000);
        }
      };

  @Override
  protected void onServiceConnected() {
    super.onServiceConnected();
    handler.removeCallbacks(tick);
    handler.post(tick);
    Scheduler.schedule(this);
  }

  @Override
  public void onAccessibilityEvent(AccessibilityEvent event) {
    if (event.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        && event.getPackageName() != null) {
      foreground = event.getPackageName().toString();
      check();
    }
  }

  private void check() {
    if (!((PowerManager) getSystemService(POWER_SERVICE)).isInteractive()
        || ((KeyguardManager) getSystemService(KEYGUARD_SERVICE)).isKeyguardLocked()) return;
    JSONObject d = Store.read(this);
    boolean sleeping = Engine.sleeping(d, ZonedDateTime.now());
    String reason = Apps.restriction(this, d, foreground);
    if (sleeping
        && !Engine.bypass(d, System.currentTimeMillis())
        && foreground.equals(Apps.launcher(this))) reason = "Sleep Mode";
    if (!reason.isEmpty()
        && !foreground.isEmpty()
        && System.currentTimeMillis() - lastLaunch > 1200) {
      lastLaunch = System.currentTimeMillis();
      Intent i =
          new Intent(this, SleepActivity.class)
              .addFlags(
                  Intent.FLAG_ACTIVITY_NEW_TASK
                      | Intent.FLAG_ACTIVITY_SINGLE_TOP
                      | Intent.FLAG_ACTIVITY_CLEAR_TOP);
      i.putExtra("reason", reason);
      i.putExtra("blocked", foreground);
      try {
        startActivity(i);
      } catch (RuntimeException ignored) {
        Scheduler.notify(
            this, 55, "FORGE restrictions are active", "Tap to open your allowed apps.", true);
      }
    }
    if (sleeping != wasSleeping) {
      wasSleeping = sleeping;
      ForgeWidget.refresh(this);
    }
  }

  @Override
  public void onInterrupt() {}

  @Override
  public void onDestroy() {
    handler.removeCallbacksAndMessages(null);
    super.onDestroy();
  }
}
