package dev.emassey0135.satellite.hook;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.view.accessibility.AccessibilityEvent;
import org.junit.Test;

/** Which window events tell the hook which app is in front, so who gets the keys. */
public class HookForegroundTest {
  private static final int STATE = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED;
  private static final int WINDOWS = AccessibilityEvent.TYPE_WINDOWS_CHANGED;
  private static final String LAUNCHER = "dev.emassey0135.satellite.launcher";
  private static final String BARD = "gov.loc.nls.dtb";

  @Test
  public void windowOfTheAppInFrontCounts() {
    assertTrue(Hook.updatesForeground(STATE, BARD, BARD));
  }

  // Seen with BARD Mobile: backing out to the home screen, BARD sends one more window event about 0.6 seconds
  // after the launcher's, while the launcher is the active window. It must not give the keys back to Backtalk.
  @Test
  public void lateWindowOfAnAppThatLeftDoesNotCount() {
    assertFalse(Hook.updatesForeground(STATE, BARD, LAUNCHER));
  }

  @Test
  public void windowEventCountsWhenTheActiveWindowIsUnknown() {
    assertTrue(Hook.updatesForeground(STATE, BARD, null));
  }

  @Test
  public void keyboardWindowDoesNotCount() {
    assertFalse(Hook.updatesForeground(STATE, "com.android.inputmethod.latin", null));
    assertFalse(Hook.updatesForeground(WINDOWS, "com.android.inputmethod.latin", "com.android.inputmethod.latin"));
  }

  @Test
  public void windowsChangedCountsForTheActiveWindow() {
    assertTrue(Hook.updatesForeground(WINDOWS, LAUNCHER, LAUNCHER));
  }

  @Test
  public void otherEventsDoNotCount() {
    assertFalse(Hook.updatesForeground(AccessibilityEvent.TYPE_VIEW_FOCUSED, BARD, BARD));
  }

  // A late window event is dropped rather than shown to Orbit, which would take that app as the one in front.
  @Test
  public void lateWindowOfAnAppThatLeftIsLate() {
    assertTrue(Hook.isLate(STATE, BARD, LAUNCHER));
  }

  @Test
  public void windowsThatAreNotLate() {
    assertFalse(Hook.isLate(STATE, BARD, BARD));
    assertFalse(Hook.isLate(STATE, BARD, null));
    assertFalse(Hook.isLate(STATE, "com.android.inputmethod.latin", LAUNCHER));
    assertFalse(Hook.isLate(WINDOWS, LAUNCHER, LAUNCHER));
  }
}
