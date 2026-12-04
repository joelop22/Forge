package com.joel.forge;

/** Shared opaque text colors and restrained glass surfaces, independent of Android. */
final class ThemePalette {
  final boolean dark;
  final int background, surface, text, muted, accent, onAccent, line, selected, onSelected, warning;

  private ThemePalette(boolean dark) {
    this.dark = dark;
    background = dark ? 0xFF10121A : 0xFFF5F3F8;
    surface = dark ? 0xFF1C2030 : 0xFFFEFDFF;
    text = dark ? 0xFFF5F3F8 : 0xFF171B2A;
    muted = dark ? 0xFFA9AEBD : 0xFF626779;
    accent = dark ? 0xFFA7AEFF : 0xFF6268CB;
    onAccent = dark ? 0xFF171B2A : 0xFFFFFFFF;
    line = dark ? 0xFF34394C : 0xFFDDDDE8;
    selected = dark ? 0xFFA7AEFF : 0xFFE2E4FF;
    onSelected = 0xFF25294C;
    warning = dark ? 0xFFEDC2A5 : 0xFF88513C;
  }

  static String normalize(String preference) {
    return "light".equals(preference) || "dark".equals(preference) ? preference : "system";
  }

  static ThemePalette resolve(String preference, boolean systemDark) {
    String mode = normalize(preference);
    return new ThemePalette("dark".equals(mode) || ("system".equals(mode) && systemDark));
  }
}
