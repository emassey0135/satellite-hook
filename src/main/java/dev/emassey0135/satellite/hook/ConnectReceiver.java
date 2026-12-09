package dev.emassey0135.satellite.hook;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.util.Log;

/**
 * Tells Backtalk and SandFly to look for braille displays again, in case the one that is on hasn't bound the Orbit
 * display since this app was allowed. Send it with
 * {@code adb shell am broadcast -f 0x20 -n dev.emassey0135.satellite.hook/.ConnectReceiver}.
 * Each uses the Orbit display once the user allows it there, which it asks when it finds this app, or with (for
 * SandFly, its names in place of Backtalk's) {@code adb shell am start -a fyi.quin.backtalk.action.ASK_BRAILLE_DISPLAY
 * -p fyi.quin.backtalk --es fyi.quin.backtalk.extra.PACKAGE dev.emassey0135.satellite.hook}.
 */
public final class ConnectReceiver extends BroadcastReceiver {
    /** Each screen reader's package, which is also the start of its names. */
    private static final String[] READERS = {"fyi.quin.backtalk", "io.github.aaron_gh.sandfly"};

    @Override public void onReceive(Context context, Intent intent) {
        for (String reader : READERS) {
            if (context.checkSelfPermission(reader + ".permission.BRAILLE_DISPLAY") != PackageManager.PERMISSION_GRANTED) {
                Log.w(KeypadDisplay.TAG, reader + "'s braille display permission isn't granted");
                continue;
            }
            context.sendBroadcast(new Intent(reader + ".action.BRAILLE_DISPLAYS_CHANGED").setPackage(reader));
        }
    }
}
