package com.joel.forge;

import static org.junit.Assert.*;

import org.junit.Test;

public class ThemePaletteTest {
  @Test
  public void explicitChoiceOverridesSystem() {
    assertFalse(ThemePalette.resolve("light", true).dark);
    assertTrue(ThemePalette.resolve("dark", false).dark);
  }

  @Test
  public void systemChoiceFollowsPhone() {
    assertTrue(ThemePalette.resolve("system", true).dark);
    assertFalse(ThemePalette.resolve("system", false).dark);
  }

  @Test
  public void oldBackupsAndUnknownModesUseSystem() {
    assertEquals("system", ThemePalette.normalize(""));
    assertEquals("system", ThemePalette.normalize("old-unknown-theme"));
  }

  @Test
  public void textAndPrimaryActionsRemainReadableInBothThemes() {
    for (String mode : new String[] {"light", "dark"}) {
      ThemePalette p = ThemePalette.resolve(mode, false);
      assertTrue(contrast(p.text, p.background) >= 7);
      assertTrue(contrast(p.muted, p.background) >= 4.5);
      assertTrue(contrast(p.onAccent, p.accent) >= 4.5);
    }
  }

  private static double luminance(int color) {
    double sum = 0;
    double[] weights = {.2126, .7152, .0722};
    for (int i = 0; i < 3; i++) {
      double c = ((color >> (16 - i * 8)) & 255) / 255.;
      sum += weights[i] * (c <= .04045 ? c / 12.92 : Math.pow((c + .055) / 1.055, 2.4));
    }
    return sum;
  }

  private static double contrast(int a, int b) {
    double x = luminance(a), y = luminance(b);
    return (Math.max(x, y) + .05) / (Math.min(x, y) + .05);
  }
}
