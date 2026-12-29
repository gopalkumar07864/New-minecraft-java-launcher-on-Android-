package net.kdt.pojavlaunch.utils;

import android.content.Context;
import androidx.annotation.Keep;

/**
 * Exact JNI binding matching AngelAuraMC/Amethyst-Android v1.1.7 native exports in:
 * - libpojavexec.so (chdir, dlopen, setLdLibraryPath, setupBridgeWindow, releaseBridgeWindow, setupExitMethod)
 * - libexithook.so (initializeHooks; requires libbytehook.so + libpojavexec.so)
 * - libpojavexec_awt.so (renderAWTScreenFrame)
 *
 * Libraries are loaded lazily via ensureLoaded() so JVM/Robolectric tests never crash on class init.
 */
@Keep
public final class JREUtils {
    private static volatile boolean sCoreLoaded = false;
    private static volatile boolean sHooksLoaded = false;
    private static volatile boolean sAwtLoaded = false;
    private static volatile String sLastLoadError = null;

    private JREUtils() {}

    public static synchronized boolean ensureLoaded() {
        if (sCoreLoaded) return true;
        try {
            // Load ByteHook first because libexithook.so has DT_NEEDED: libbytehook.so, libpojavexec.so
            try {
                System.loadLibrary("bytehook");
            } catch (UnsatisfiedLinkError ignored) {
                // Optional if only libpojavexec.so is needed
            }
            System.loadLibrary("pojavexec");
            sCoreLoaded = true;
            try {
                System.loadLibrary("exithook");
                sHooksLoaded = true;
            } catch (UnsatisfiedLinkError ignored) {
                // Hooks optional if ByteHook unavailable
            }
            try {
                System.loadLibrary("pojavexec_awt");
                sAwtLoaded = true;
            } catch (UnsatisfiedLinkError ignored) {
                // Optional AWT bridge
            }
            sLastLoadError = null;
            return true;
        } catch (Throwable t) {
            sLastLoadError = t.getClass().getSimpleName() + ": " + t.getMessage();
            return false;
        }
    }

    public static boolean isCoreLoaded() {
        return sCoreLoaded;
    }

    public static boolean isHooksLoaded() {
        return sHooksLoaded;
    }

    public static boolean isAwtLoaded() {
        return sAwtLoaded;
    }

    public static String getLastLoadError() {
        return sLastLoadError;
    }

    public static native int chdir(String path);

    public static native boolean dlopen(String libPath);

    public static native void setLdLibraryPath(String ldLibraryPath);

    public static native void setupBridgeWindow(Object surface);

    public static native void releaseBridgeWindow();

    public static native void initializeHooks();

    public static native void setupExitMethod(Context context);

    public static native int[] renderAWTScreenFrame();
}
