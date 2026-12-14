package dev.emassey0135.satellite.hook;

import android.app.Service;
import android.content.ComponentName;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Bundle;
import android.os.IBinder;
import android.os.RemoteException;
import android.os.SystemClock;
import android.util.Log;

import com.orbit.olympus_sdk.IOlympusSDKCallback;
import com.orbit.screenreader.IScreenReaderService;
import com.orbit.screenreader.IUARTKeypadCallback;

/**
 * The Orbit's built-in keys as a braille display for the screen reader that reads Android apps, Backtalk or SandFly,
 * through its braille display API. The two APIs are the same but for their names, so each has a small service of its
 * own ({@link OrbitDisplayService} for Backtalk, {@link SandFlyDisplayService} for SandFly) that hands its host to this
 * as a {@link Host}.
 *
 * <p>The screen reader binds the service once the user has allowed this app as a braille display in it. Once the screen
 * reader has connected to it as the display's host, it registers with Orbit's screen reader for keypad events under this
 * app's package name ({@link #KEYPAD_NAME}), and Orbit's screen reader stays quiet in the apps the other one reads; the
 * hook in Orbit's screen reader ({@link ChordFreer}) hands the keypad to that name while the app in front is one the
 * other screen reader reads, and Orbit's own apps and self-voicing apps take it back themselves. Keys are turned into
 * braille keys and commands here, so neither screen reader knows anything about Orbit. Only one of them is on at a time;
 * if both were, the last to connect would have the keys.
 *
 * <p>The Orbit Speak and Orbit Player have no braille cells, so the display has none and {@code showCells} is never
 * called.
 */
abstract class KeypadDisplay extends Service {
    static final String TAG = "OrbitDisplay";
    /** The name this app registers with Orbit's keypad under: its own app ID. */
    static final String KEYPAD_NAME = BuildConfig.APPLICATION_ID;
    /** An arrow's extra: whether the screen reader was typing in a text field (see {@link Hook#editingField}). */
    static final String EDITING = BuildConfig.APPLICATION_ID + ".EDITING";
    /**
     * An arrow's extras while editing: whether the cursor was at the start, and at the end, of the field, and on its
     * first, and its last, line.
     */
    static final String AT_START = BuildConfig.APPLICATION_ID + ".AT_START";
    static final String AT_END = BuildConfig.APPLICATION_ID + ".AT_END";
    static final String ON_FIRST_LINE = BuildConfig.APPLICATION_ID + ".ON_FIRST_LINE";
    static final String ON_LAST_LINE = BuildConfig.APPLICATION_ID + ".ON_LAST_LINE";
    private static final String DISPLAY_NAME = "Orbit";
    /** The Satellite Launcher's receiver that starts a screen reader again after it crashed. */
    private static final String LAUNCHER = "dev.emassey0135.satellite.launcher";
    private static final String READER_GONE = "dev.emassey0135.satellite.action.READER_GONE";

    /** The screen reader's side of the display: the same four calls in either API. */
    interface Host {
        void start(String name, int cellCount) throws RemoteException;
        void stop() throws RemoteException;
        void brailleKeys(int dots, boolean space) throws RemoteException;
        void command(String name, int argument) throws RemoteException;
    }

    /**
     * The display that registered with Orbit's keypad last. Both register under {@link #KEYPAD_NAME}, and when the user
     * switches screen readers, the new one's display can register before the old one's is destroyed; only the one
     * registered may unregister, or the old one would take the new one's keys away.
     */
    private static KeypadDisplay registered;

    private final NumpadBrailleKeyboard numpad = new NumpadBrailleKeyboard();
    private volatile Host host;
    private volatile IScreenReaderService orbit;
    private boolean bound;

    /** The display's binder, in the screen reader's API, which calls {@link #hostConnected} with its host. */
    abstract IBinder display();

    /** The name of the command that opens the screen reader's own menu. */
    abstract String menuCommand();

    /** The screen reader's package. */
    abstract String readerPackage();

    /** The screen reader has connected to the display as its host. */
    final void hostConnected(Host h) {
        host = h;
        if (orbit == null) return; // both happen once Orbit is connected
        register();
        startDisplay();
    }

    private final IOlympusSDKCallback sdkCallback = new IOlympusSDKCallback.Stub() {
        @Override public void onScreenReaderReady() { register(); }
        @Override public void onUtteranceStart(String utteranceId) { }
        @Override public void onUtteranceDone(String utteranceId) { }
        @Override public void onUtteranceError(String utteranceId) { }
    };

    private final IUARTKeypadCallback keypadCallback = new IUARTKeypadCallback.Stub() {
        @Override public boolean onInternalKeyEvent(Bundle event) {
            try { onKey(event); } catch (RuntimeException e) { Log.e(TAG, "key failed", e); }
            return true;
        }
        @Override public void onAdjustVolume(boolean increase) { }
    };

    private final ServiceConnection orbitConnection = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name, IBinder binder) {
            orbit = IScreenReaderService.Stub.asInterface(binder);
            // Orbit calls onScreenReaderReady straight away if it is ready, or once it is, which registers.
            try {
                orbit.registerSDKCallback(sdkCallback);
            } catch (RemoteException e) {
                Log.e(TAG, "registerSDKCallback", e);
                register();
            }
            startDisplay();
        }
        @Override public void onServiceDisconnected(ComponentName name) {
            orbit = null;
            stopDisplay();
        }
        /** Orbit's screen reader was updated or stopped; this binding won't come back, so bind again. */
        @Override public void onBindingDied(ComponentName name) {
            orbit = null;
            stopDisplay();
            unbindOrbit();
            bindOrbit();
        }
    };

    @Override public IBinder onBind(Intent intent) {
        bindOrbit();
        return display();
    }

    @Override public void onDestroy() {
        IScreenReaderService s = orbit;
        boolean mine;
        synchronized (KeypadDisplay.class) {
            mine = registered == this;
            if (mine) registered = null;
        }
        if (s != null && mine) {
            try { s.unregisterKeypadCallback(KEYPAD_NAME); } catch (RemoteException ignored) { }
        }
        // The screen reader let go of the display: it was turned off, or it crashed, maybe before the display had
        // registered again after an earlier crash. After a crash Android may not start it again, so the launcher checks,
        // and starts it again if it is still meant to be on (not if it was turned off, or the user switched).
        if (host != null) {
            Log.i(TAG, readerPackage() + " let go of the display; asking the launcher to check on it");
            sendBroadcast(new Intent(READER_GONE)
                    .setComponent(new ComponentName(LAUNCHER, LAUNCHER + ".ReaderWatch"))
                    .putExtra("reader", readerPackage()));
        }
        unbindOrbit();
        host = null;
        super.onDestroy();
    }

    private void bindOrbit() {
        if (bound) return;
        bound = bindService(OrbitScreenReader.bindIntent(), orbitConnection, BIND_AUTO_CREATE);
        if (!bound) Log.e(TAG, "couldn't bind Orbit's screen reader");
    }

    private void unbindOrbit() {
        if (!bound) return;
        bound = false;
        try { unbindService(orbitConnection); } catch (IllegalArgumentException ignored) { }
        orbit = null;
    }

    /**
     * Take keypad events, once both Orbit and the other screen reader are connected. That one connects only after
     * checking that the user allows this display, so while it isn't in use Orbit's routing and speech are left alone.
     */
    private void register() {
        IScreenReaderService s = orbit;
        if (s == null || host == null) return;
        synchronized (KeypadDisplay.class) {
            registered = this;
        }
        try { s.registerKeypadCallback(KEYPAD_NAME, keypadCallback); } catch (RemoteException e) { Log.e(TAG, "registerKeypadCallback", e); }
    }

    private void startDisplay() {
        Host h = host;
        if (h == null) return;
        try { h.start(DISPLAY_NAME, 0); } catch (RemoteException e) { Log.e(TAG, "start", e); }
    }

    private void stopDisplay() {
        Host h = host;
        if (h == null) return;
        try { h.stop(); } catch (RemoteException e) { Log.e(TAG, "stop", e); }
    }

    // ---- Keys ------------------------------------------------------------------------------------------------------

    private void onKey(Bundle event) {
        Host h = host;
        if (h == null) return;
        int action = event.getInt("action", -1);
        String keyName = event.getString("keyName", "");
        boolean longPress = event.getBoolean("isLongPress", false);
        try {
            if (NumpadBrailleKeyboard.brailleKeyFor(keyName) != null) {
                NumpadBrailleKeyboard.Cell cell = numpad.onKey(keyName, action, longPress, SystemClock.uptimeMillis());
                if (cell == null) return;
                if (cell.keys.size() == 1) singleKey(h, cell.keys.first(), cell.longPress, null);
                else chord(h, String.join("_", cell.keys));
            } else if (action == 1) {
                // A held key is pressed again with the long press flag set, so act on the release, when it is
                // known whether the key was held.
                ArrowCommands.Field field = event.getBoolean(EDITING, false)
                        ? ArrowCommands.Field.at(event.getBoolean(AT_START, false), event.getBoolean(AT_END, false),
                                event.getBoolean(ON_FIRST_LINE, false), event.getBoolean(ON_LAST_LINE, false))
                        : null;
                singleKey(h, keyName, longPress, field);
            } else if (action == 3) {
                chord(h, keyName); // keys pressed together arrive as one chord, such as SPACE_DOT1_DOT2
            }
        } catch (RemoteException e) {
            Log.e(TAG, "couldn't send key " + keyName, e);
        }
    }

    /**
     * One key on its own. The arrows and OK work as on an Orbit Writer: left and right move by item (held: to the
     * first or last), up and down move by the reading control (held: choose another one), OK activates (held: long
     * press). While typing in a text field, the arrows move the cursor instead (see {@link ArrowCommands}). Dots 7
     * and 8 are backspace and enter.
     */
    private void singleKey(Host h, String keyName, boolean longPress, ArrowCommands.Field field)
            throws RemoteException {
        String arrow = ArrowCommands.of(keyName, longPress, field);
        if (arrow != null) {
            h.command(arrow, 0);
            return;
        }
        switch (keyName) {
            case "OK": case "SELECT": h.command(longPress ? "LONG_PRESS_CURRENT" : "ACTIVATE_CURRENT", 0); return;
            case "DOT7": h.command(longPress ? "DEL_WORD" : "KEY_DEL", 0); return;
            case "DOT8": h.command("ACTIVATE_CURRENT", 0); return;
            case "SPACE": h.brailleKeys(0, true); return;
            // The Orbit Player's keys. Orbit's screen reader keeps HOME unless the hook hands it over.
            case "BACK": h.command("GLOBAL_BACK", 0); return;
            case "HOME": h.command(longPress ? "GLOBAL_RECENTS" : "GLOBAL_HOME", 0); return;
            case "MENU": h.command(menuCommand(), 0); return;
            default:
                if (keyName.length() == 4 && keyName.startsWith("DOT")) h.brailleKeys(dots(keyName), false);
        }
    }

    /** Keys pressed together, named like {@code SPACE_DOT1_DOT2}: the screen reader runs the command bound to them, or types. */
    private static void chord(Host h, String keyName) throws RemoteException {
        boolean space = false;
        int dots = 0;
        for (String token : keyName.split("_")) {
            if (token.equals("SPACE")) space = true;
            else if (token.startsWith("DOT")) dots |= dots(token);
        }
        if (dots != 0 || space) h.brailleKeys(dots, space);
    }

    /** The dot bit for {@code DOTn}: bit 0 is dot 1. */
    private static int dots(String token) {
        int dot = token.charAt(3) - '0';
        return dot >= 1 && dot <= 8 ? 1 << (dot - 1) : 0;
    }
}
