package dev.emassey0135.satellite.hook;

import android.os.IBinder;

import fyi.quin.backtalk.braille.IBrailleDisplay;
import fyi.quin.backtalk.braille.IBrailleDisplayHost;

/**
 * The Orbit's keys as a braille display for Backtalk ({@link KeypadDisplay}), through Backtalk's braille display API. Its
 * name is from before SandFly had one too, and stays, as Backtalk and setup know it.
 */
public final class OrbitDisplayService extends KeypadDisplay {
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

    @Override String readerPackage() { return "fyi.quin.backtalk"; }

    @Override String menuCommand() { return "OPEN_TALKBACK_MENU"; }
}
