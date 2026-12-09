package dev.emassey0135.satellite.hook;

import android.os.IBinder;

import io.github.aaron_gh.sandfly.braille.IBrailleDisplay;
import io.github.aaron_gh.sandfly.braille.IBrailleDisplayHost;

/**
 * The Orbit's keys as a braille display for SandFly ({@link KeypadDisplay}), through SandFly's braille display API: the
 * same as Backtalk's, under SandFly's names, which SandFly 0.8.0 and later use.
 */
public final class SandFlyDisplayService extends KeypadDisplay {
    private final IBrailleDisplay.Stub display = new IBrailleDisplay.Stub() {
        @Override public void onHostConnected(IBrailleDisplayHost h) {
            hostConnected(new Host() {
                @Override public void start(String name, int cellCount) throws android.os.RemoteException { h.start(name, cellCount); }
                @Override public void stop() throws android.os.RemoteException { h.stop(); }
                @Override public void brailleKeys(int dots, boolean space) throws android.os.RemoteException { h.brailleKeys(dots, space); }
                @Override public void command(String name, int argument) throws android.os.RemoteException { h.command(name, argument); }
            });
        }
        @Override public void showCells(byte[] cells) { }
    };

    @Override IBinder display() { return display; }

    @Override String readerPackage() { return "io.github.aaron_gh.sandfly"; }

    @Override String menuCommand() { return "OPEN_SANDFLY_MENU"; }
}
