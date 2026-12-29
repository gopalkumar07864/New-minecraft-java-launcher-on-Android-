package net.kdt.pojavlaunch;

import android.content.Context;
import androidx.annotation.Keep;

/**
 * Callback target invoked by libpojavexec.so (stdio_is.c -> nominal_exit) via
 * GetStaticMethodID("showExitMessage", "(Landroid/content/Context;IZ)V").
 * Routes JVM exit/signal codes directly back to GOPAL GAME'S GameProcessEngine without
 * requiring an AppCompat Activity dependency.
 */
@Keep
public class ExitActivity {
    public interface ExitHandler {
        void onExit(int code, boolean isSignal);
    }

    private static volatile ExitHandler sExitHandler;

    public static void setExitHandler(ExitHandler handler) {
        sExitHandler = handler;
    }

    @Keep
    public static void showExitMessage(Context ctx, int code, boolean isSignal) {
        ExitHandler handler = sExitHandler;
        if (handler != null) {
            handler.onExit(code, isSignal);
        }
    }
}
