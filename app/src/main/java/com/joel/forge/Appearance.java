package com.joel.forge;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;

final class Appearance {
  static ThemePalette palette(Context c) {
    boolean night =
        (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
            == Configuration.UI_MODE_NIGHT_YES;
    return ThemePalette.resolve(Store.read(c).optString("theme", "system"), night);
  }

  static void apply(Activity a) {
    ThemePalette p = palette(a);
    Ui.use(p);
    a.setTheme(p.dark ? R.style.ForgeDark : R.style.ForgeLight);
  }
}
