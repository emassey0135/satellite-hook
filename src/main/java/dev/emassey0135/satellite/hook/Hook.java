package dev.emassey0135.satellite.hook;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import android.widget.EditText;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

import org.luckypray.dexkit.DexKitBridge;

/**
 * Keeps Orbit's screen reader out of apps that something else speaks for: apps that declare the self-voicing
 * meta-data, and third-party apps while Backtalk or SandFly reads them with the Orbit display. Only Android API names are
 * hooked, so obfuscation in Orbit's builds doesn't affect it. It also loads {@link AlarmFix} into the alarm clock and
 * {@link UpdaterFix} into the updater.
 */
public class Hook implements IXposedHookLoadPackage {
    static final String TAG = "SatelliteHook";
    static final String TARGET = "com.orbit.screenreader";
    static final String SERVICE = "com.orbit.screenreader.ScreenReaderAccessibilityService";
    /** Package name Orbit sees for windows it should leave alone; any com.orbit. name puts it in native mode. */
    static final String ALIAS = "com.orbit.external";
    static final String SELF_VOICING = "orbit.self_voicing";
    /** The screen readers for Android apps, which the Orbit display serves: Backtalk and SandFly, by package. */
    static final String[] READERS = {"fyi.quin.backtalk", "io.github.aaron_gh.sandfly"};
    static final long CACHE_MS = 10_000;

    /**
     * True while the foreground app is one Backtalk or SandFly handles: a third-party app, with one of them enabled,
     * that is NOT self-voicing. Only then does {@link ChordFreer} divert Orbit's command chords. Self-voicing and
     * com.orbit apps leave this false, so Orbit keeps handling their review chords as usual.
     */
    static volatile boolean readerForeground = false;

    /** The screen reader service's context, kept for {@link RemoteMode} (set on the first accessibility event). */
    static volatile Context context;

    final Map<String, long[]> selfVoicing = new HashMap<>();

    /**
     * Tells Orbit's screen reader again about the window in front, through {@link #filter}, as if it had just appeared,
     * so that it reads it or leaves it alone, and sends its keys, as it now should.
     */
    static void replayForeground() {
        new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
            try {
                AccessibilityService service = (AccessibilityService) context;
                if (service == null) return;
                AccessibilityNodeInfo root = service.getRootInActiveWindow();
                if (root == null) return;
                AccessibilityEvent event = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED);
                event.setPackageName(root.getPackageName());
                event.setClassName(root.getClassName());
                root.recycle();
                Log.d(TAG, "window of " + event.getPackageName() + " shown to Orbit again");
                service.onAccessibilityEvent(event);
            } catch (Throwable t) {
                Log.e(TAG, "window not shown to Orbit again", t);
            }
        });
    }

    /**
     * Log how starting up went, also to LSPosed's own log, which keeps all of each boot whatever the size of Android's
     * log. Setup reads it there to check that the hook works.
     */
    static void status(String message) {
        Log.i(TAG, message);
        XposedBridge.log(TAG + ": " + message);
    }

    static void status(String message, Throwable t) {
        Log.e(TAG, message, t);
        XposedBridge.log(TAG + ": " + message + ": " + t);
    }

    @Override public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lp) throws Throwable {
        if (AlarmFix.PACKAGE.equals(lp.packageName)) {
            try { new AlarmFix().install(); } catch (Throwable t) { status("alarm fix not installed", t); }
            return;
        }
        if (UpdaterFix.PACKAGE.equals(lp.packageName)) {
            try { UpdaterFix.install(lp.classLoader); } catch (Throwable t) { status("updater fix not installed", t); }
            return;
        }
        if (!TARGET.equals(lp.packageName)) return;
        Class<?> c = Class.forName(SERVICE, false, lp.classLoader);
        Method m = null;
        for (Class<?> k = c; k != null && m == null; k = k.getSuperclass()) {
            try { m = k.getDeclaredMethod("onAccessibilityEvent", AccessibilityEvent.class); } catch (NoSuchMethodException ignored) { }
        }
        if (m == null) { status("onAccessibilityEvent not found"); return; }
        XposedBridge.hookMethod(m, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                try { filter(param); } catch (Throwable t) { Log.e(TAG, "filter failed", t); }
            }
        });
        Log.i(TAG, "hooked " + m);
        // The keypad router and the remote mode report handler are obfuscated; find both in one DexKit scan.
        try {
            System.loadLibrary("dexkit");
            try (DexKitBridge bridge = DexKitBridge.create(lp.classLoader, true)) {
                ChordFreer.install(bridge, lp.classLoader);
                RemoteMode.install(bridge, lp.classLoader);
            }
        } catch (Throwable t) {
            status("DexKit unavailable; chord pass-through and remote mode shortcuts disabled", t);
        }
    }

    /**
     * Whether a window event from pkg, while activePkg owns the active window (null if unknown), says which app is in
     * front: a window event that isn't a keyboard's or {@link #isLate late}.
     */
    static boolean updatesForeground(int type, String pkg, String activePkg) {
        if (type != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && type != AccessibilityEvent.TYPE_WINDOWS_CHANGED) {
            return false;
        }
        // A keyboard window doesn't change which app is in front.
        return !isKeyboard(pkg) && !isLate(type, pkg, activePkg);
    }

    /**
     * Whether a window event from pkg comes from an app that isn't in front, while activePkg owns the active window
     * (null if unknown). An app that was just left can send one more window event after the next app's (BARD Mobile
     * does, backing out to the home screen), which would otherwise give the keys back to the screen reader, and tell
     * Orbit that the app was in front again.
     */
    static boolean isLate(int type, String pkg, String activePkg) {
        return type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && !isKeyboard(pkg) && activePkg != null
                && !activePkg.equals(pkg);
    }

    private static boolean isKeyboard(String pkg) {
        return pkg != null && pkg.contains("inputmethod");
    }

    /**
     * The text field the screen reader is typing in (see {@link ArrowCommands#editing}), or null if it isn't typing.
     */
    static ArrowCommands.Field editingField() {
        AccessibilityService service = (AccessibilityService) context;
        if (service == null) return null;
        String ime = Settings.Secure.getString(service.getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
        if (!ArrowCommands.readersKeyboard(ime, READERS)) return null;
        boolean shown = false;
        for (AccessibilityWindowInfo window : service.getWindows()) {
            if (window.getType() == AccessibilityWindowInfo.TYPE_INPUT_METHOD) shown = true;
        }
        if (!shown) return null;
        AccessibilityNodeInfo read = service.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY);
        if (read == null) return null;
        ArrowCommands.Field field = null;
        if (ArrowCommands.editing(true, read.isFocused(), isTextField(read.getClassName()))) {
            // An empty field gives its hint as its text.
            CharSequence text = read.isShowingHintText() ? null : read.getText();
            field = ArrowCommands.Field.of(text, read.isMultiLine(),
                    read.getTextSelectionStart(), read.getTextSelectionEnd());
        }
        read.recycle();
        return field;
    }

    /** Whether an item's class is an EditText, as the screen readers require of a field they type in. */
    private static boolean isTextField(CharSequence className) {
        if (className == null) return false;
        try {
            return EditText.class.isAssignableFrom(
                    Class.forName(className.toString(), false, EditText.class.getClassLoader()));
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }

    void filter(XC_MethodHook.MethodHookParam param) {
        AccessibilityService service = (AccessibilityService) param.thisObject;
        context = service;
        AccessibilityEvent e = (AccessibilityEvent) param.args[0];
        if (e == null) return;
        int type = e.getEventType();
        String pkg;
        String activePkg = null;
        if (type == AccessibilityEvent.TYPE_WINDOWS_CHANGED || type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            AccessibilityNodeInfo root = service.getRootInActiveWindow();
            if (root == null && type == AccessibilityEvent.TYPE_WINDOWS_CHANGED) return;
            if (root != null) {
                activePkg = root.getPackageName() == null ? null : root.getPackageName().toString();
                root.recycle();
            }
        }
        if (type == AccessibilityEvent.TYPE_WINDOWS_CHANGED) {
            pkg = activePkg;
        } else {
            pkg = e.getPackageName() == null ? null : e.getPackageName().toString();
        }
        if (updatesForeground(type, pkg, activePkg)) {
            readerForeground = pkg != null && readerHandled(service, pkg);
        }
        if (pkg == null || !handledElsewhere(service, pkg)) return;
        if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            if (isLate(type, pkg, activePkg)) {
                // Shown to Orbit under the alias, it would think an app it leaves alone is in front again.
                Log.d(TAG, "late window of " + pkg + " dropped: " + activePkg + " is in front");
                param.setResult(null);
                return;
            }
            // Delivered events are sealed, so hand Orbit an unsealed copy under the alias instead.
            AccessibilityEvent alias = AccessibilityEvent.obtain(type);
            alias.setPackageName(ALIAS);
            alias.setClassName(e.getClassName());
            alias.setEventTime(e.getEventTime());
            alias.getText().addAll(e.getText());
            param.args[0] = alias;
            Log.d(TAG, "window of " + pkg + " shown to Orbit as " + ALIAS);
        } else {
            param.setResult(null);
        }
    }

    /**
     * Whether Orbit should stay quiet in {@code pkg}. For Backtalk or SandFly, that needs the Orbit display registered
     * too: without it they can't be used from the keypad, so Orbit keeps speaking rather than leave the app silent.
     */
    boolean handledElsewhere(Context context, String pkg) {
        if (orbitReads(pkg)) return false;
        return isSelfVoicing(context, pkg) || (readerEnabled(context) && ChordFreer.displayRegistered());
    }

    /**
     * A third-party app Backtalk or SandFly drives (one of them enabled, not self-voicing): the only case where chords are
     * diverted.
     * {@link ChordFreer} checks that the Orbit display is registered on each key, so it doesn't matter here.
     */
    boolean readerHandled(Context context, String pkg) {
        if (orbitReads(pkg)) return false;
        return readerEnabled(context) && !isSelfVoicing(context, pkg);
    }

    /** Orbit's own apps and keyboards, which Orbit's screen reader always reads. */
    static boolean orbitReads(String pkg) {
        return pkg.startsWith("com.orbit.") || pkg.contains("inputmethod");
    }

    /** Whether Backtalk or SandFly is on. */
    boolean readerEnabled(Context context) {
        String enabled = Settings.Secure.getString(context.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        return readerIn(enabled);
    }

    /** Whether a list of enabled accessibility services has Backtalk or SandFly in it. */
    static boolean readerIn(String enabled) {
        if (enabled == null) return false;
        for (String reader : READERS) if (enabled.contains(reader + "/")) return true;
        return false;
    }

    boolean isSelfVoicing(Context context, String pkg) {
        long now = SystemClock.uptimeMillis();
        long[] cached = selfVoicing.get(pkg);
        if (cached != null && now - cached[1] < CACHE_MS) return cached[0] != 0;
        boolean result = false;
        try {
            ApplicationInfo ai = context.getPackageManager().getApplicationInfo(pkg, PackageManager.GET_META_DATA);
            Bundle md = ai.metaData;
            result = md != null && md.getBoolean(SELF_VOICING, false);
        } catch (PackageManager.NameNotFoundException ignored) { }
        selfVoicing.put(pkg, new long[] {result ? 1 : 0, now});
        return result;
    }
}
