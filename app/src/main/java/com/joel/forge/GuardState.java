package com.joel.forge;

/** No old package observation may be replayed indefinitely by a timer. */
final class GuardState {
  private String foreground = "";
  private long observedAt = -1, handoffUntil;
  private int generation;

  void handoff(String pkg, long now) {
    foreground = pkg;
    observedAt = now;
    handoffUntil = now + 2000;
    generation++;
  }

  int observe(String pkg, boolean fullScreen, boolean safe, boolean launcher, long now) {
    if (pkg == null || pkg.isEmpty()) return generation;
    if (launcher && now < handoffUntil) return generation;
    if (!fullScreen && !safe) return generation;
    foreground = pkg;
    observedAt = now;
    generation++;
    return generation;
  }

  int generation() {
    return generation;
  }

  String fresh(int token, long now) {
    return token == generation && observedAt >= 0 && now >= observedAt && now - observedAt <= 1500
        ? foreground
        : "";
  }
}
