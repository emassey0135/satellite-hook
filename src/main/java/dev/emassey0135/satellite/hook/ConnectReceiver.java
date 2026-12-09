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
    @Override public void onReceive(Context context, Intent intent) {
        // Each screen reader's package is also the start of its names.
        for (String reader : Hook.READERS) {
            if (context.checkSelfPermission(reader + ".permission.BRAILLE_DISPLAY") != PackageManager.PERMISSION_GRANTED) {
                Log.w(KeypadDisplay.TAG, reader + "'s braille display permission isn't granted");
                continue;
            }
            context.sendBroadcast(new Intent(reader + ".action.BRAILLE_DISPLAYS_CHANGED").setPackage(reader));
        }
    }
}
