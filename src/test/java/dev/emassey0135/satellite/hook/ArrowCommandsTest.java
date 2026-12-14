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
  private static final ArrowCommands.Field MIDDLE = ArrowCommands.Field.of("cat", false, 1, 1);
  private static final ArrowCommands.Field START = ArrowCommands.Field.of("cat", false, 0, 0);
  private static final ArrowCommands.Field END = ArrowCommands.Field.of("cat", false, 3, 3);
  private static final ArrowCommands.Field EMPTY = ArrowCommands.Field.of("", false, 0, 0);
  /** Three lines, "one\ntwo\nsix", with the cursor in "two". */
  private static final ArrowCommands.Field MIDDLE_LINE = ArrowCommands.Field.of("one\ntwo\nsix", true, 5, 5);
  /** The same with the cursor in "one" (not at the start), and in "six" (not at the end). */
  private static final ArrowCommands.Field FIRST_LINE = ArrowCommands.Field.of("one\ntwo\nsix", true, 1, 1);
  private static final ArrowCommands.Field LAST_LINE = ArrowCommands.Field.of("one\ntwo\nsix", true, 9, 9);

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

  // While editing, the screen readers type the dots of any command they don't take for editing, so the arrows must
  // send the ones they do: left and right by character, up and down by line.
  @Test
  public void editingArrowsMoveTheCursor() {
    assertEquals("NAV_CHARACTER_PREVIOUS", ArrowCommands.of("LEFT", false, MIDDLE_LINE));
    assertEquals("NAV_CHARACTER_NEXT", ArrowCommands.of("RIGHT", false, MIDDLE_LINE));
    assertEquals("NAV_LINE_PREVIOUS", ArrowCommands.of("UP", false, MIDDLE_LINE));
    assertEquals("NAV_LINE_NEXT", ArrowCommands.of("DOWN", false, MIDDLE_LINE));
  }

  @Test
  public void heldEditingArrowsMoveByWordOrToStartOrEnd() {
    assertEquals("NAV_WORD_PREVIOUS", ArrowCommands.of("LEFT", true, MIDDLE_LINE));
    assertEquals("NAV_WORD_NEXT", ArrowCommands.of("RIGHT", true, MIDDLE_LINE));
    assertEquals("NAV_TOP", ArrowCommands.of("UP", true, MIDDLE_LINE));
    assertEquals("NAV_BOTTOM", ArrowCommands.of("DOWN", true, MIDDLE_LINE));
  }

  // Where the cursor can't move, the screen reader reads on by character or word instead, which leaves the field.
  // Going to the start or end keeps the cursor in the field, and the screen reader says "beginning of field" or "end
  // of field".
  @Test
  public void leftAtTheStartStaysInTheField() {
    assertEquals("NAV_TOP", ArrowCommands.of("LEFT", false, START));
    assertEquals("NAV_TOP", ArrowCommands.of("LEFT", true, START));
    assertEquals("NAV_CHARACTER_NEXT", ArrowCommands.of("RIGHT", false, START));
    assertEquals("NAV_WORD_NEXT", ArrowCommands.of("RIGHT", true, START));
  }

  @Test
  public void rightAtTheEndStaysInTheField() {
    assertEquals("NAV_BOTTOM", ArrowCommands.of("RIGHT", false, END));
    assertEquals("NAV_BOTTOM", ArrowCommands.of("RIGHT", true, END));
    assertEquals("NAV_CHARACTER_PREVIOUS", ArrowCommands.of("LEFT", false, END));
    assertEquals("NAV_WORD_PREVIOUS", ArrowCommands.of("LEFT", true, END));
  }

  @Test
  public void leftAndRightStayInAnEmptyField() {
    assertEquals("NAV_TOP", ArrowCommands.of("LEFT", false, EMPTY));
    assertEquals("NAV_BOTTOM", ArrowCommands.of("RIGHT", false, EMPTY));
    assertEquals("NAV_TOP", ArrowCommands.of("LEFT", true, EMPTY));
    assertEquals("NAV_BOTTOM", ArrowCommands.of("RIGHT", true, EMPTY));
  }

  // A single-line field can't move by line, so up and down go to its start and end.
  @Test
  public void upAndDownInASingleLineFieldGoToStartAndEnd() {
    assertEquals("NAV_TOP", ArrowCommands.of("UP", false, MIDDLE));
    assertEquals("NAV_BOTTOM", ArrowCommands.of("DOWN", false, MIDDLE));
  }

  @Test
  public void upOnTheFirstLineAndDownOnTheLastStayInTheField() {
    assertEquals("NAV_TOP", ArrowCommands.of("UP", false, FIRST_LINE));
    assertEquals("NAV_LINE_NEXT", ArrowCommands.of("DOWN", false, FIRST_LINE));
    assertEquals("NAV_BOTTOM", ArrowCommands.of("DOWN", false, LAST_LINE));
    assertEquals("NAV_LINE_PREVIOUS", ArrowCommands.of("UP", false, LAST_LINE));
  }

  @Test
  public void otherKeysAreNotArrows() {
    assertNull(ArrowCommands.of("OK", false, MIDDLE));
    assertNull(ArrowCommands.of("BACK", false, READING));
    assertFalse(ArrowCommands.isArrow("OK"));
    assertFalse(ArrowCommands.isArrow("SPACE_LEFT_DOT1"));
    assertTrue(ArrowCommands.isArrow("LEFT"));
    assertTrue(ArrowCommands.isArrow("DOWN"));
  }

  @Test
  public void fieldEdgesForEveryCursorPosition() {
    String text = "abcde";
    for (int length = 0; length <= text.length(); length++) {
      for (int cursor = 0; cursor <= length; cursor++) {
        ArrowCommands.Field field = ArrowCommands.Field.of(text.substring(0, length), false, cursor, cursor);
        String at = "length " + length + ", cursor " + cursor;
        assertEquals(at, cursor == 0, field.atStart);
        assertEquals(at, cursor == length, field.atEnd);
      }
    }
  }

  // The cursor is on a line from just after the newline before it up to and including the newline after it.
  @Test
  public void linesForEveryCursorPosition() {
    String text = "ab\ncd\nef";
    for (int cursor = 0; cursor <= text.length(); cursor++) {
      ArrowCommands.Field field = ArrowCommands.Field.of(text, true, cursor, cursor);
      String at = "cursor " + cursor;
      assertEquals(at, cursor <= 2, field.onFirstLine);
      assertEquals(at, cursor >= 6, field.onLastLine);
    }
  }

  @Test
  public void aSingleLineFieldIsAllOnItsFirstAndLastLine() {
    ArrowCommands.Field field = ArrowCommands.Field.of("ab\ncd", false, 1, 1);
    assertTrue(field.onFirstLine);
    assertTrue(field.onLastLine);
  }

  // A selection isn't at an edge unless both its ends are, since a character move first collapses it.
  @Test
  public void selectionIsAtAnEdgeOnlyWhenBothEndsAre() {
    ArrowCommands.Field all = ArrowCommands.Field.of("cat", false, 0, 3);
    assertFalse(all.atStart);
    assertFalse(all.atEnd);
    ArrowCommands.Field lines = ArrowCommands.Field.of("ab\ncd\nef", true, 1, 7);
    assertTrue(lines.onFirstLine);
    assertTrue(lines.onLastLine);
  }

  // The accessibility tree gives -1 when it doesn't know the cursor; then let the screen reader decide.
  @Test
  public void unknownCursorIsNotAtAnEdge() {
    ArrowCommands.Field unknown = ArrowCommands.Field.of("ab\ncd", true, -1, -1);
    assertFalse(unknown.atStart);
    assertFalse(unknown.atEnd);
    assertFalse(unknown.onFirstLine);
    assertFalse(unknown.onLastLine);
  }

  @Test
  public void emptyFieldIsAtBothEdgesWhateverTheCursor() {
    for (ArrowCommands.Field empty :
        new ArrowCommands.Field[] {
          ArrowCommands.Field.of("", true, -1, -1), ArrowCommands.Field.of(null, false, 0, 0)
        }) {
      assertTrue(empty.atStart);
      assertTrue(empty.atEnd);
      assertTrue(empty.onFirstLine);
      assertTrue(empty.onLastLine);
    }
  }
}
