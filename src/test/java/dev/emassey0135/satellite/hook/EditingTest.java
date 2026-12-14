package dev.emassey0135.satellite.hook;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * When the screen reader is typing in a text field, as Backtalk and SandFly decide it: their braille keyboard is in use
 * and shown, and the item they read (the accessibility focus) is a text field with the input focus.
 */
public class EditingTest {
  private static final String[] READERS = {"fyi.quin.backtalk", "io.github.aaron_gh.sandfly"};

  @Test
  public void typingInTheFieldItReads() {
    assertTrue(ArrowCommands.editing(true, true, true));
  }

  // Back closes the keyboard, but the field keeps the input focus.
  @Test
  public void notWhenTheKeyboardIsClosed() {
    assertFalse(ArrowCommands.editing(false, true, true));
  }

  // Seen in YouTube's search: the field opens with the input focus while the screen reader still reads another item.
  @Test
  public void notWhenTheScreenReaderReadsAnotherItem() {
    assertFalse(ArrowCommands.editing(true, false, false));
    assertFalse(ArrowCommands.editing(true, false, true));
  }

  @Test
  public void notInAnItemThatIsNotATextField() {
    assertFalse(ArrowCommands.editing(true, true, false));
  }

  @Test
  public void theScreenReadersBrailleKeyboards() {
    assertTrue(ArrowCommands.readersKeyboard(
        "fyi.quin.backtalk/com.google.android.accessibility.brailleime.BrailleIme", READERS));
    assertTrue(ArrowCommands.readersKeyboard(
        "io.github.aaron_gh.sandfly/com.google.android.accessibility.brailleime.BrailleIme", READERS));
  }

  // With another keyboard in use, the screen readers don't type, so the arrows must keep navigating.
  @Test
  public void notAnotherKeyboard() {
    assertFalse(ArrowCommands.readersKeyboard(
        "com.android.inputmethod.latin/.LatinIME", READERS));
    assertFalse(ArrowCommands.readersKeyboard("fyi.quin.backtalkextra/.Ime", READERS));
    assertFalse(ArrowCommands.readersKeyboard(null, READERS));
  }
}
