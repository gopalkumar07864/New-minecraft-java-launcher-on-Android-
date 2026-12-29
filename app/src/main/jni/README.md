# GOPAL GAME'S Native JNI Bridge & Upstream Dependencies (LGPL-3.0)

## Integrated Verified Prebuilts (`arm64-v8a`)
Official, SHA-256-verified binaries extracted from **AngelAuraMC/Amethyst-Android v1.1.7** (active LGPL-3.0 successor to archived `PojavLauncherTeam/PojavLauncher`, commit `56194e3d317a407c452dfc243722877bf552cf83`, APK SHA-256 `6b5579e93f50a62f4d96279683bb447325e5a4de9015deae787eee56c248211f`):

- **Core JNI Bridge (`app/src/main/jniLibs/arm64-v8a/`)**: `libpojavexec.so`, `libpojavexec_awt.so`, `libexithook.so`, `libbytehook.so` (ByteHook 1.0.9), `liblinkerhook.so`, `libawt_xawt.so`, `libawt_headless.so`, `libcutils.so`.
- **Renderers (`app/src/main/jniLibs/arm64-v8a/`)**: `libmobileglues.so`, `libng_gl4es.so`, `libEGL_angle.so`, `libGLESv2_angle.so`, `libzink_dri.so`, `libEGL_mesa.so`, `libglapi.so`.
- **Pre-existing preserved PojavLauncher libraries**: `libgl4es_114.so`, `libOSMesa.so`, `libvulkan_freedreno.so`, `libVkLayer_khronos_timeline_semaphore.so`, `liblwjgl.so`, `liblwjgl_opengl.so`, `liblwjgl_stb.so`, `liblwjgl_nanovg.so`, `liblwjgl_tinyfd.so`, `libopenal.so`, `libfreetype.so`, `libjnidispatch.so`, `libunpack200.so`.
- **Java Component Assets (`app/src/main/assets/components/`)**: LWJGL 3.3.3 (`lwjgl-3.3.3-merged-modules.jar` providing `org.lwjgl.glfw.GLFW` & `CallbackBridge`, plus module JARs and `arm64-v8a` natives), Caciocavallo Java 8 & 17+, `forge_installer.jar`, `arc_dns_injector.jar`, `methods_injector_agent`, Log4j RCE XML patches, and `dependency_manifest.json`.

## Origin of `libistdio.so`
`libistdio.so` does **not** exist as a separate library in upstream `PojavLauncherTeam/PojavLauncher` or `AngelAuraMC/Amethyst-Android`. The source file `stdio_is.c` is compiled directly inside **`libpojavexec.so`** (`LOCAL_MODULE := pojavexec` in `Android.mk`). Its JNI symbols (`Java_net_kdt_pojavlaunch_Logger_begin`, `appendToLog`, `setLogListener`, `JREUtils_setupExitMethod`) are verified exported inside `libpojavexec.so`.

## Reproducible Scripts
- Refresh/verify upstream dependencies:
  ```bash
  python3 scripts/fetch_upstream_deps.py
  ```
- Optional local NDK rebuild (Android Studio / Linux workstation with **NDK 27.3.13750724** + `com.bytedance:bytehook:1.0.9` prefab):
  ```bash
  ./scripts/build_native_android_studio.sh arm64-v8a
  # Or via Gradle:
  ./gradlew assembleDebug -PenableNativeBuild=true
  ```

## License
Upstream PojavLauncher and Amethyst-Android native/Java components are licensed under **LGPL-3.0**. See `app/src/main/assets/licenses/AMETHYST_LGPL_3.0_LICENSE.txt` and companion third-party license notices.
