package dev.emassey0135.satellite.hook;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * When the screen reader is typing in a text field, as Backtalk decides it: its keyboard is shown, and the field it
 * reads (its accessibility focus) is editable and has the input focus.
 */
public class EditingTest {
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
  public void notInAFieldThatCantBeEdited() {
    assertFalse(ArrowCommands.editing(true, true, false));
  }
}
