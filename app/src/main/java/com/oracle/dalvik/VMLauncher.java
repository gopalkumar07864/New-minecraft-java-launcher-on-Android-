package com.oracle.dalvik;

import androidx.annotation.Keep;

/**
 * Exact JNI binding matching libpojavexec.so export:
 * Java_com_oracle_dalvik_VMLauncher_launchJVM
 * (Upstream: AngelAuraMC/Amethyst-Android v1.1.7, LGPL-3.0)
 */
@Keep
public final class VMLauncher {
    private VMLauncher() {}

    public static native int launchJVM(String[] args);
}
