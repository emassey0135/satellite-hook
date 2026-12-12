package dev.emassey0135.satellite.hook;

/** The screen reader command for each arrow key. */
final class ArrowCommands {
    private ArrowCommands() {}

    /**
     * Whether the screen reader is typing in a text field, as Backtalk decides it: its keyboard is shown, and the item
     * it reads (its accessibility focus) is editable and has the input focus. The input focus alone isn't enough: a
     * field keeps it after Back closes the keyboard, and gets it when it opens while the screen reader reads another
     * item.
     */
    static boolean editing(boolean keyboard, boolean readFieldHasInputFocus, boolean readFieldEditable) {
        return keyboard && readFieldHasInputFocus && readFieldEditable;
    }

    /** The text field the screen reader is typing in: whether the cursor is at its start or its end. */
    static final class Field {
        final boolean atStart;
        final boolean atEnd;

        private Field(boolean atStart, boolean atEnd) {
            this.atStart = atStart;
            this.atEnd = atEnd;
        }

        static Field at(boolean atStart, boolean atEnd) {
            return new Field(atStart, atEnd);
        }

        /**
         * The field from its text's length and the selection's ends, which are equal for a cursor and -1 if unknown.
         * An empty field is at both edges, wherever its cursor is said to be.
         */
        static Field of(int textLength, int selectionStart, int selectionEnd) {
            if (textLength == 0) return new Field(true, true);
            return new Field(selectionStart == 0 && selectionEnd == 0,
                    selectionStart == textLength && selectionEnd == textLength);
        }
    }

    /**
     * The command for keyName, held or not, or null if it isn't an arrow. While editing, Backtalk types the
     * dots of any command it doesn't take for editing, so there the arrows move the cursor: left and right by
     * character, up to the start, and down to the end.
     *
     * @param field the text field the screen reader is typing in, or null if it isn't typing
     */
    static String of(String keyName, boolean longPress, Field field) {
        if (field != null) {
            switch (keyName) {
                // Where the cursor can't move, Backtalk would read on by character and leave the field; going to the
                // start or end keeps it in the field, and Backtalk says "beginning of field" or "end of field".
                case "LEFT": return longPress || field.atStart ? "NAV_TOP" : "NAV_CHARACTER_PREVIOUS";
                case "RIGHT": return longPress || field.atEnd ? "NAV_BOTTOM" : "NAV_CHARACTER_NEXT";
                case "UP": return "NAV_TOP";
                case "DOWN": return "NAV_BOTTOM";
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
