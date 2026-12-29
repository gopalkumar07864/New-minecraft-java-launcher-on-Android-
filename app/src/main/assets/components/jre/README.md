# GOPAL GAME'S — Amethyst-Android / PojavLauncher JRE Bundle Directory

To bundle pre-compiled Android OpenJDK runtimes natively inside the APK (following the
exact layout used by `AngelAuraMC/Amethyst-Android`, LGPL-3.0):

1. Obtain Android-compiled OpenJDK builds (NOT desktop Linux JREs) from:
   - `https://github.com/AngelAuraMC/Amethyst-Android` (CI artifacts / `components/jre/`)
   - `https://github.com/PojavLauncherTeam/android-openjdk-build-multiarch`

2. Place the unpacked JRE folders here (matching your target device ABI, e.g. `arm64-v8a`):
   - `app/src/main/assets/components/jre/jre-8/` (for MC 1.7.10 – 1.16.5)
   - `app/src/main/assets/components/jre/jre-17/` (for MC 1.17 – 1.20.4)
   - `app/src/main/assets/components/jre/jre-21/` (for MC 1.20.5 – 1.21.x)

3. Rebuild the APK in Android Studio (`./gradlew assembleDebug`).
   On first launch, GOPAL GAME'S automatically unpacks bundled runtimes into:
   `<filesDir>/gopal_minecraft/runtimes/jre-<major>/`
   and sets executable permissions on `bin/java` where permitted.

Alternatively, users can import a real Android JRE `.zip` bundle directly from
**Java Settings → Import JRE Bundle (.ZIP)** inside the app.

## Licensing Notice
PojavLauncher and Amethyst-Android components are licensed under LGPL-3.0.
Preserve all copyright notices, source distribution obligations, and upstream licenses.
