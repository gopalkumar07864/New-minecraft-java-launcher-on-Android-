package net.kdt.pojavlaunch;

import androidx.annotation.Keep;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Exact JNI binding matching libpojavexec.so (stdio_is.c):
 * Java_net_kdt_pojavlaunch_Logger_begin
 * Java_net_kdt_pojavlaunch_Logger_appendToLog
 * Java_net_kdt_pojavlaunch_Logger_setLogListener
 * (Upstream: AngelAuraMC/Amethyst-Android v1.1.7, LGPL-3.0)
 */
@Keep
public class Logger {
    private static final CopyOnWriteArrayList<eventLogListener> logListeners = new CopyOnWriteArrayList<>();

    public static native void appendToLog(String text);

    public static native void begin(String logFilePath);

    public static void addLogListener(eventLogListener listener) {
        if (listener == null) return;
        boolean wasEmpty = logListeners.isEmpty();
        logListeners.add(listener);
        if (wasEmpty) {
            try {
                setLogListener(Logger::onEventLogged);
            } catch (UnsatisfiedLinkError ignored) {
                // Native library not loaded (e.g. JVM unit tests)
            }
        }
    }

    public static void removeLogListener(eventLogListener listener) {
        if (listener == null) return;
        logListeners.remove(listener);
        if (logListeners.isEmpty()) {
            try {
                setLogListener(null);
            } catch (UnsatisfiedLinkError ignored) {
                // Native library not loaded
            }
        }
    }

    private static void onEventLogged(String text) {
        for (eventLogListener listener : logListeners) {
            listener.onEventLogged(text);
        }
    }

    @Keep
    public interface eventLogListener {
        void onEventLogged(String text);
    }

    private static native void setLogListener(eventLogListener logListener);
}
