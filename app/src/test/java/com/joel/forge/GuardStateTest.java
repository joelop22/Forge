package com.joel.forge;

import static org.junit.Assert.*;

import org.junit.Test;

public class GuardStateTest {
  @Test
  public void stalePackageCannotBeReplayedAtTenSeconds() {
    GuardState s = new GuardState();
    int t = s.observe("launcher", true, false, true, 100);
    assertEquals("launcher", s.fresh(t, 280));
    assertEquals("", s.fresh(t, 10100));
  }

  @Test
  public void allowedSwitchInvalidatesPendingLauncherRedirect() {
    GuardState s = new GuardState();
    int t = s.observe("launcher", true, false, true, 100);
    s.observe("spotify", true, true, false, 150);
    assertEquals("", s.fresh(t, 280));
    assertEquals("spotify", s.fresh(s.generation(), 280));
  }

  @Test
  public void openingAllowedAppIgnoresTransientLauncher() {
    GuardState s = new GuardState();
    s.handoff("spotify", 100);
    s.observe("launcher", true, false, true, 150);
    assertEquals("spotify", s.fresh(s.generation(), 280));
  }

  @Test
  public void keyboardAndSystemUiCancelOldRedirect() {
    GuardState s = new GuardState();
    int t = s.observe("blocked", true, false, false, 100);
    s.observe("keyboard", false, true, false, 150);
    assertEquals("", s.fresh(t, 280));
    assertEquals("keyboard", s.fresh(s.generation(), 280));
  }

  @Test
  public void backgroundNonFullscreenEventCannotReplaceAllowedApp() {
    GuardState s = new GuardState();
    s.observe("whatsapp", true, true, false, 100);
    s.observe("blocked", false, false, false, 150);
    assertEquals("whatsapp", s.fresh(s.generation(), 280));
  }
}
