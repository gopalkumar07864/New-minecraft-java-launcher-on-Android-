package org.lwjgl.glfw;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.util.DisplayMetrics;
import androidx.annotation.Keep;
import androidx.annotation.Nullable;
import dalvik.annotation.optimization.CriticalNative;
import net.kdt.pojavlaunch.utils.JREUtils;

/**
 * Exact JNI binding matching libpojavexec.so (input_bridge_v3.c).
 * All method names and signatures verified against AngelAuraMC/Amethyst-Android v1.1.7:
 *   Callbacks looked up via GetStaticMethodID:
 *     - accessAndroidClipboard(ILjava/lang/String;)Ljava/lang/String;
 *     - onGrabStateChanged(Z)V
 *     - onDirectInputEnable()V
 *     - getAndroidDPI()F
 *     - notifyLauncher(I[I)Z
 *   Natives registered by registerFunctions():
 *     - nativeSetUseInputStackQueue(Z)V
 *     - nativeSendChar(C)Z
 *     - nativeSendCharMods(CI)Z
 *     - nativeSendKey(IIII)V
 *     - nativeSendCursorPos(FF)V
 *     - nativeSendMouseButton(III)V
 *     - nativeSendScroll(DD)V
 *     - nativeSendScreenSize(II)V
 */
@Keep
public class CallbackBridge {
    public static final int CLIPBOARD_COPY = 2000;
    public static final int CLIPBOARD_PASTE = 2001;
    public static final int CLIPBOARD_OPEN = 2002;

    public interface GrabListener {
        void onGrabState(boolean isGrabbing);
    }

    private static volatile boolean sIsGrabbing = false;
    private static volatile Context sAppContext = null;
    private static volatile GrabListener sGrabListener = null;

    public static volatile int windowWidth = 1280;
    public static volatile int windowHeight = 720;

    public static void attachContext(Context context) {
        sAppContext = context != null ? context.getApplicationContext() : null;
    }

    public static void setGrabListener(@Nullable GrabListener listener) {
        sGrabListener = listener;
    }

    public static boolean isGrabbing() {
        return sIsGrabbing;
    }

    @Keep
    public static @Nullable String accessAndroidClipboard(int type, String copy) {
        Context ctx = sAppContext;
        if (ctx == null) return null;
        try {
            ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm == null) return null;
            if (type == CLIPBOARD_COPY && copy != null) {
                cm.setPrimaryClip(ClipData.newPlainText("Minecraft", copy));
                return copy;
            } else if (type == CLIPBOARD_PASTE) {
                ClipData data = cm.getPrimaryClip();
                if (data != null && data.getItemCount() > 0) {
                    CharSequence cs = data.getItemAt(0).coerceToText(ctx);
                    return cs != null ? cs.toString() : null;
                }
            }
        } catch (Throwable ignored) {
            return null;
        }
        return null;
    }

    @Keep
    private static void onGrabStateChanged(final boolean grabbing) {
        sIsGrabbing = grabbing;
        GrabListener listener = sGrabListener;
        if (listener != null) {
            listener.onGrabState(grabbing);
        }
    }

    @Keep
    private static void onDirectInputEnable() {
        // Optional direct gamepad callback hook
    }

    @Keep
    private static float getAndroidDPI() {
        Context ctx = sAppContext;
        if (ctx == null) return 160f;
        DisplayMetrics dm = ctx.getResources().getDisplayMetrics();
        return dm != null ? dm.densityDpi : 160f;
    }

    @Keep
    private static boolean notifyLauncher(int type, int... action) {
        return true;
    }

    public static void sendUpdateWindowSize(int width, int height) {
        windowWidth = Math.max(1, width);
        windowHeight = Math.max(1, height);
        if (JREUtils.isCoreLoaded()) {
            nativeSendScreenSize(windowWidth, windowHeight);
        }
    }

    public static void sendKeySafe(int key, int scancode, int action, int mods) {
        if (JREUtils.isCoreLoaded()) {
            nativeSendKey(key, scancode, action, mods);
        }
    }

    public static void sendMouseButtonSafe(int button, int action, int mods) {
        if (JREUtils.isCoreLoaded()) {
            nativeSendMouseButton(button, action, mods);
        }
    }

    public static void sendCursorPosSafe(float x, float y) {
        if (JREUtils.isCoreLoaded()) {
            nativeSendCursorPos(x, y);
        }
    }

    public static void sendScrollSafe(double xoffset, double yoffset) {
        if (JREUtils.isCoreLoaded()) {
            nativeSendScroll(xoffset, yoffset);
        }
    }

    @Keep @CriticalNative public static native void nativeSetUseInputStackQueue(boolean useInputStackQueue);
    @Keep @CriticalNative public static native boolean nativeSendChar(char codepoint);
    @Keep @CriticalNative public static native boolean nativeSendCharMods(char codepoint, int mods);
    @Keep @CriticalNative public static native void nativeSendKey(int key, int scancode, int action, int mods);
    @Keep @CriticalNative public static native void nativeSendCursorPos(float x, float y);
    @Keep @CriticalNative public static native void nativeSendMouseButton(int button, int action, int mods);
    @Keep @CriticalNative public static native void nativeSendScroll(double xoffset, double yoffset);
    @Keep @CriticalNative public static native void nativeSendScreenSize(int width, int height);
    @Keep public static native void nativeSetWindowAttrib(int attrib, int value);
    @Keep public static native boolean nativeSetInputReady(boolean inputReady);
    @Keep public static native void nativeSetGrabbing(boolean grabbing);
    @Keep public static native void nativeSendCursorEnter(int entered);
}
