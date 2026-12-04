package com.joel.forge;

import android.app.Application;
import android.content.res.Configuration;

public class ForgeApplication extends Application {
  @Override
  public void onConfigurationChanged(Configuration configuration) {
    super.onConfigurationChanged(configuration);
    ForgeWidget.refresh(this);
  }
}
