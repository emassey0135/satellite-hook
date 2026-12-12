package dev.emassey0135.satellite.hook;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** The command each arrow key sends to the screen reader, when reading and when typing in a text field. */
public class ArrowCommandsTest {
  private static final ArrowCommands.Field READING = null;
  /** "cat" with the cursor after the "c". */
  private static final ArrowCommands.Field MIDDLE = ArrowCommands.Field.of(3, 1, 1);
  private static final ArrowCommands.Field START = ArrowCommands.Field.of(3, 0, 0);
  private static final ArrowCommands.Field END = ArrowCommands.Field.of(3, 3, 3);
  private static final ArrowCommands.Field EMPTY = ArrowCommands.Field.of(0, 0, 0);

  @Test
  public void readingArrowsMoveByItemAndReadingGranularity() {
    assertEquals("NAV_ITEM_PREVIOUS", ArrowCommands.of("LEFT", false, READING));
    assertEquals("NAV_ITEM_NEXT", ArrowCommands.of("RIGHT", false, READING));
    assertEquals(
        "NAVIGATE_BY_READING_GRANULARITY_OR_ADJUST_READING_CONTROL_BACKWARD",
        ArrowCommands.of("UP", false, READING));
    assertEquals(
        "NAVIGATE_BY_READING_GRANULARITY_OR_ADJUST_READING_CONTROL_FORWARD",
        ArrowCommands.of("DOWN", false, READING));
  }

  @Test
  public void heldReadingArrows() {
    assertEquals("NAV_TOP", ArrowCommands.of("LEFT", true, READING));
    assertEquals("NAV_BOTTOM", ArrowCommands.of("RIGHT", true, READING));
    assertEquals("PREVIOUS_READING_CONTROL", ArrowCommands.of("UP", true, READING));
    assertEquals("NEXT_READING_CONTROL", ArrowCommands.of("DOWN", true, READING));
  }

  // While editing, Backtalk types the dots of any command it doesn't take for editing, so the arrows must send the
  // ones it does: left and right by character, up to the start, and down to the end.
  @Test
  public void editingArrowsMoveTheCursor() {
    assertEquals("NAV_CHARACTER_PREVIOUS", ArrowCommands.of("LEFT", false, MIDDLE));
    assertEquals("NAV_CHARACTER_NEXT", ArrowCommands.of("RIGHT", false, MIDDLE));
    assertEquals("NAV_TOP", ArrowCommands.of("UP", false, MIDDLE));
    assertEquals("NAV_BOTTOM", ArrowCommands.of("DOWN", false, MIDDLE));
  }

  @Test
  public void heldEditingArrowsMoveTheCursorToStartOrEnd() {
    assertEquals("NAV_TOP", ArrowCommands.of("LEFT", true, MIDDLE));
    assertEquals("NAV_BOTTOM", ArrowCommands.of("RIGHT", true, MIDDLE));
    assertEquals("NAV_TOP", ArrowCommands.of("UP", true, MIDDLE));
    assertEquals("NAV_BOTTOM", ArrowCommands.of("DOWN", true, MIDDLE));
  }

  // Where the cursor can't move, Backtalk reads on by character instead, which leaves the field. Sending what up and
  // down send keeps the cursor in the field, and Backtalk says "beginning of field" or "end of field".
  @Test
  public void leftAtTheStartStaysInTheField() {
    assertEquals("NAV_TOP", ArrowCommands.of("LEFT", false, START));
    assertEquals("NAV_CHARACTER_NEXT", ArrowCommands.of("RIGHT", false, START));
  }

  @Test
  public void rightAtTheEndStaysInTheField() {
    assertEquals("NAV_BOTTOM", ArrowCommands.of("RIGHT", false, END));
    assertEquals("NAV_CHARACTER_PREVIOUS", ArrowCommands.of("LEFT", false, END));
  }

  @Test
  public void leftAndRightStayInAnEmptyField() {
    assertEquals("NAV_TOP", ArrowCommands.of("LEFT", false, EMPTY));
    assertEquals("NAV_BOTTOM", ArrowCommands.of("RIGHT", false, EMPTY));
  }

  @Test
  public void otherKeysAreNotArrows() {
    assertNull(ArrowCommands.of("OK", false, MIDDLE));
    assertNull(ArrowCommands.of("BACK", false, READING));
  }

  @Test
  public void fieldEdgesForEveryCursorPosition() {
    for (int length = 0; length <= 5; length++) {
      for (int cursor = 0; cursor <= length; cursor++) {
        ArrowCommands.Field field = ArrowCommands.Field.of(length, cursor, cursor);
        String at = "length " + length + ", cursor " + cursor;
        assertEquals(at, cursor == 0, field.atStart);
        assertEquals(at, cursor == length, field.atEnd);
      }
    }
  }

  // A selection isn't at an edge unless both its ends are, since a character move first collapses it.
  @Test
  public void selectionIsAtAnEdgeOnlyWhenBothEndsAre() {
    ArrowCommands.Field all = ArrowCommands.Field.of(3, 0, 3);
    assertFalse(all.atStart);
    assertFalse(all.atEnd);
  }

  // The accessibility tree gives -1 when it doesn't know the cursor; then let the screen reader decide.
  @Test
  public void unknownCursorIsNotAtAnEdge() {
    ArrowCommands.Field unknown = ArrowCommands.Field.of(3, -1, -1);
    assertFalse(unknown.atStart);
    assertFalse(unknown.atEnd);
  }

  @Test
  public void emptyFieldIsAtBothEdgesWhateverTheCursor() {
    ArrowCommands.Field empty = ArrowCommands.Field.of(0, -1, -1);
    assertTrue(empty.atStart);
    assertTrue(empty.atEnd);
  }
}
