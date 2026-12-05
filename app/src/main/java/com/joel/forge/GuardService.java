package com.joel.forge;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.*;
import android.os.*;
import android.view.accessibility.AccessibilityEvent;
import java.time.ZonedDateTime;
import org.json.JSONObject;

/** Package-only, event-driven restrictions. No screen-content retrieval or gesture interception. */
public class GuardService extends AccessibilityService {
  private static java.lang.ref.WeakReference<GuardService> active =
      new java.lang.ref.WeakReference<>(null);
  private final Handler handler = new Handler(Looper.getMainLooper());
  private final GuardState observation = new GuardState();
  private long lastLaunch;
  private boolean wasSleeping;
  private final Runnable tick =
      new Runnable() {
        public void run() {
          boolean sleeping = Engine.sleeping(Store.read(GuardService.this), ZonedDateTime.now());
          if (sleeping != wasSleeping) {
            wasSleeping = sleeping;
            ForgeWidget.refresh(GuardService.this);
          }
          // State/clock maintenance only. Never relaunch using a stale accessibility event.
          handler.postDelayed(this, 1000);
        }
      };

  public static void handoff(String pkg) {
    GuardService s = active.get();
    if (s != null) s.observation.handoff(pkg, SystemClock.uptimeMillis());
  }

  @Override
  protected void onServiceConnected() {
    super.onServiceConnected();
    active = new java.lang.ref.WeakReference<>(this);
    handler.removeCallbacks(tick);
    handler.post(tick);
    Scheduler.schedule(this);
  }

  @Override
  public void onAccessibilityEvent(AccessibilityEvent event) {
    if (event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        || event.getPackageName() == null) return;
    String pkg = event.getPackageName().toString();
    JSONObject d = Store.read(this);
    boolean safe = Apps.critical(this).contains(pkg) || Apps.allowed(this, d, false).contains(pkg);
    int token =
        observation.observe(
            pkg,
            event.isFullScreen(),
            safe,
            pkg.equals(Apps.launcher(this)),
            SystemClock.uptimeMillis());
    handler.postDelayed(() -> check(token), 180);
  }

  private void check(int token) {
    if (!getSystemService(PowerManager.class).isInteractive()
        || getSystemService(KeyguardManager.class).isKeyguardLocked()) return;
    String pkg = observation.fresh(token, SystemClock.uptimeMillis());
    if (pkg.isEmpty()) return;
    JSONObject d = Store.read(this);
    String reason = Apps.restriction(this, d, pkg);
    if (reason.isEmpty() || SystemClock.uptimeMillis() - lastLaunch < 1200) return;
    // Ignore a source superseded by a later resumed activity when usage access is enabled.
    String confirmed = Apps.recentForeground(this);
    if (!confirmed.isEmpty() && !confirmed.equals(pkg)) return;
    lastLaunch = SystemClock.uptimeMillis();
    observation.handoff(getPackageName(), lastLaunch);
    try {
      startActivity(
          new Intent(this, SleepActivity.class)
              .addFlags(
                  Intent.FLAG_ACTIVITY_NEW_TASK
                      | Intent.FLAG_ACTIVITY_SINGLE_TOP
                      | Intent.FLAG_ACTIVITY_CLEAR_TOP)
              .putExtra("reason", reason)
              .putExtra("blocked", pkg));
    } catch (RuntimeException ignored) {
      Scheduler.notify(
          this, 55, "FORGE restrictions are active", "Tap to open your allowed apps.", true);
    }
  }

  @Override
  public void onInterrupt() {}

  @Override
  public void onDestroy() {
    handler.removeCallbacksAndMessages(null);
    if (active.get() == this) active.clear();
    super.onDestroy();
  }
}
