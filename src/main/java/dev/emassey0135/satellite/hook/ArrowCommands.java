package dev.emassey0135.satellite.hook;

/** The screen reader command for each arrow key. */
final class ArrowCommands {
    private ArrowCommands() {}

    /** Whether keyName is one of the arrows. */
    static boolean isArrow(String keyName) {
        switch (keyName) {
            case "LEFT": case "RIGHT": case "UP": case "DOWN": return true;
            default: return false;
        }
    }

    /**
     * Whether the screen reader is typing in a text field, as Backtalk and SandFly decide it: their braille keyboard
     * is the keyboard in use and is shown, and the item they read (the accessibility focus) is a text field with the
     * input focus. The input focus alone isn't enough: a field keeps it after Back closes the keyboard, and gets it when
     * it opens while the screen reader reads another item.
     */
    static boolean editing(boolean readerKeyboard, boolean readHasInputFocus, boolean readIsTextField) {
        return readerKeyboard && readHasInputFocus && readIsTextField;
    }

    /**
     * Whether ime, the keyboard in use (Android's default input method, as package/class), is the braille keyboard of
     * one of the screen readers, given by package.
     */
    static boolean readersKeyboard(String ime, String... readers) {
        if (ime == null) return false;
        for (String reader : readers) if (ime.startsWith(reader + "/")) return true;
        return false;
    }

    /**
     * The text field the screen reader is typing in: whether the cursor is at its start or its end, and on its first
     * or last line.
     */
    static final class Field {
        final boolean atStart;
        final boolean atEnd;
        final boolean onFirstLine;
        final boolean onLastLine;

        private Field(boolean atStart, boolean atEnd, boolean onFirstLine, boolean onLastLine) {
            this.atStart = atStart;
            this.atEnd = atEnd;
            this.onFirstLine = onFirstLine;
            this.onLastLine = onLastLine;
        }

        static Field at(boolean atStart, boolean atEnd, boolean onFirstLine, boolean onLastLine) {
            return new Field(atStart, atEnd, onFirstLine, onLastLine);
        }

        /**
         * The field from its text (null if empty), whether it takes more than one line, and the selection's ends,
         * which are equal for a cursor and -1 if unknown. An empty field is at both edges, wherever its cursor is said
         * to be, and a single-line field is all on its first and last line. Lines are taken as the text's paragraphs:
         * the screen readers' line commands move by paragraph in a text field.
         */
        static Field of(CharSequence text, boolean multiLine, int selectionStart, int selectionEnd) {
            int length = text == null ? 0 : text.length();
            if (length == 0) return new Field(true, true, true, true);
            boolean atStart = selectionStart == 0 && selectionEnd == 0;
            boolean atEnd = selectionStart == length && selectionEnd == length;
            if (!multiLine) return new Field(atStart, atEnd, true, true);
            if (selectionStart < 0 || selectionEnd < 0 || selectionStart > length || selectionEnd > length) {
                return new Field(atStart, atEnd, false, false);
            }
            String s = text.toString();
            int first = Math.min(selectionStart, selectionEnd);
            int last = Math.max(selectionStart, selectionEnd);
            return new Field(atStart, atEnd, s.lastIndexOf('\n', first - 1) < 0, s.indexOf('\n', last) < 0);
        }
    }

    /**
     * The command for keyName, held or not, or null if it isn't an arrow. While editing, Backtalk and SandFly type the
     * dots of any command they don't take for editing, so there the arrows move the cursor: left and right by
     * character (held: by word), up and down by line (held: to the start or end).
     *
     * @param field the text field the screen reader is typing in, or null if it isn't typing
     */
    static String of(String keyName, boolean longPress, Field field) {
        if (field != null) {
            // Where the cursor can't move that way, the screen reader would read on out of the field instead (and in
            // a single-line field it can't move by line at all); going to the start or end keeps it in the field, and
            // the screen reader says "beginning of field" or "end of field".
            switch (keyName) {
                case "LEFT":
                    if (field.atStart) return "NAV_TOP";
                    return longPress ? "NAV_WORD_PREVIOUS" : "NAV_CHARACTER_PREVIOUS";
                case "RIGHT":
                    if (field.atEnd) return "NAV_BOTTOM";
                    return longPress ? "NAV_WORD_NEXT" : "NAV_CHARACTER_NEXT";
                case "UP": return longPress || field.onFirstLine ? "NAV_TOP" : "NAV_LINE_PREVIOUS";
                case "DOWN": return longPress || field.onLastLine ? "NAV_BOTTOM" : "NAV_LINE_NEXT";
                default: return null;
            }
        }
        switch (keyName) {
            case "LEFT": return longPress ? "NAV_TOP" : "NAV_ITEM_PREVIOUS";
            case "RIGHT": return longPress ? "NAV_BOTTOM" : "NAV_ITEM_NEXT";
            case "UP":
                return longPress ? "PREVIOUS_READING_CONTROL"
                        : "NAVIGATE_BY_READING_GRANULARITY_OR_ADJUST_READING_CONTROL_BACKWARD";
            case "DOWN":
                return longPress ? "NEXT_READING_CONTROL"
                        : "NAVIGATE_BY_READING_GRANULARITY_OR_ADJUST_READING_CONTROL_FORWARD";
            default: return null;
        }
    }
}
