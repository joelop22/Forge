package com.joel.forge;

import android.app.*;
import android.content.*;
import android.os.Bundle;
import java.time.ZonedDateTime;
import org.json.JSONObject;

public class HomeActivity extends Activity {
  @Override
  public void onCreate(Bundle b) {
    Appearance.apply(this);
    super.onCreate(b);
  }

  @Override
  protected void onNewIntent(Intent i) {
    super.onNewIntent(i);
    setIntent(i);
  }

  @Override
  protected void onResume() {
    super.onResume();
    route();
  }

  private void route() {
    JSONObject d = Store.read(this);
    if (Engine.sleeping(d, ZonedDateTime.now()) && !Engine.bypass(d, System.currentTimeMillis())) {
      startActivity(
          new Intent(this, SleepActivity.class)
              .addFlags(
                  Intent.FLAG_ACTIVITY_NEW_TASK
                      | Intent.FLAG_ACTIVITY_CLEAR_TOP
                      | Intent.FLAG_ACTIVITY_SINGLE_TOP));
      return;
    }
    Intent home = HomeMode.usual(this, d);
    if (home != null) {
      try {
        GuardService.handoff(home.getComponent().getPackageName());
        startActivity(home);
        return;
      } catch (RuntimeException ignored) {
      }
    }
    Ui.use(Appearance.palette(this));
    android.widget.LinearLayout p = Ui.col(this);
    Ui.pad(p, 24, 48, 24, 24);
    p.setBackground(Ui.ambient(this));
    setContentView(p);
    p.addView(Ui.bold(this, "Choose your usual home", 26, Ui.TEXT));
    p.addView(
        Ui.text(
            this,
            "Open FORGE Settings → Sleep → FORGE Home mode to choose your regular launcher, or"
                + " change the default Home app in Android settings.",
            15,
            Ui.MUTED));
    p.addView(
        Ui.button(
            this,
            "Open FORGE settings",
            true,
            () ->
                startActivity(
                    new Intent(this, ManageActivity.class).putExtra("route", "settings"))));
    p.addView(
        Ui.action(
            this,
            "Android Home settings",
            () -> startActivity(new Intent(android.provider.Settings.ACTION_HOME_SETTINGS))));
  }
}
