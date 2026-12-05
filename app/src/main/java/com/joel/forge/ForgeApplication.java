package com.joel.forge;

import android.app.Application;
import android.content.res.Configuration;

public class ForgeApplication extends Application {
  @Override
  public void onCreate() {
    super.onCreate();
    registerActivityLifecycleCallbacks(
        new ActivityLifecycleCallbacks() {
          public void onActivityResumed(android.app.Activity a) {
            GuardService.handoff(getPackageName());
          }

          public void onActivityCreated(android.app.Activity a, android.os.Bundle b) {}

          public void onActivityStarted(android.app.Activity a) {}

          public void onActivityPaused(android.app.Activity a) {}

          public void onActivityStopped(android.app.Activity a) {}

          public void onActivitySaveInstanceState(android.app.Activity a, android.os.Bundle b) {}

          public void onActivityDestroyed(android.app.Activity a) {}
        });
  }

  @Override
  public void onConfigurationChanged(Configuration configuration) {
    super.onConfigurationChanged(configuration);
    ForgeWidget.refresh(this);
  }
}
