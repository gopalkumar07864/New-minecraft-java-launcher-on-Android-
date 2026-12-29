package net.kdt.pojavlaunch;

import androidx.annotation.Keep;
import dalvik.annotation.optimization.CriticalNative;

/**
 * Used by libpojavexec.so JNI_OnLoad (tryCriticalNative) to detect whether ART supports
 * @CriticalNative calling convention before registering CallbackBridge input functions.
 * (Upstream: AngelAuraMC/Amethyst-Android v1.1.7, LGPL-3.0)
 */
@Keep
public class CriticalNativeTest {
    @CriticalNative
    public static native void testCriticalNative(int arg0, int arg1);

    public static void invokeTest() {
        testCriticalNative(0, 0);
    }
}
