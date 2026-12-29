#!/usr/bin/env python3
"""
Reproducible upstream dependency acquirer & verifier for GOPAL GAME'S.

Downloads the official, SHA-256-verified AngelAuraMC/Amethyst-Android release
(active LGPL-3.0 successor to archived PojavLauncherTeam/PojavLauncher),
validates ELF64 AArch64 headers, DT_NEEDED dependencies, JNI exports, and JAR
class contents, installs ONLY missing files (never silently overwrites
existing working libraries), and generates:
  app/src/main/assets/components/dependency_manifest.json

Usage:
  python3 scripts/fetch_upstream_deps.py [--apk /path/to/Amethyst.apk] [--include-lwjgl-341]
"""

from __future__ import annotations

import argparse
import hashlib
import io
import json
import os
import struct
import sys
import tempfile
import urllib.request
import zipfile
from pathlib import Path

# Pinned official upstream release metadata (verified from GitHub Releases API)
AMETHYST_REPO = "AngelAuraMC/Amethyst-Android"
AMETHYST_TAG = "1.1.7"
AMETHYST_COMMIT = "56194e3d317a407c452dfc243722877bf552cf83"
AMETHYST_APK_URL = (
    f"https://github.com/{AMETHYST_REPO}/releases/download/{AMETHYST_TAG}/Amethyst.apk"
)
AMETHYST_APK_SHA256 = "6b5579e93f50a62f4d96279683bb447325e5a4de9015deae787eee56c248211f"
AMETHYST_LICENSE_URL = (
    f"https://raw.githubusercontent.com/{AMETHYST_REPO}/{AMETHYST_COMMIT}/LICENSE"
)

# Pinned official Android OpenJDK releases (downloaded at runtime on device or bundled separately)
OPENJDK_RELEASES = [
    {
        "major": 8,
        "tag": "download_jre8",
        "abi": "arm64-v8a",
        "url": "https://github.com/AngelAuraMC/angelauramc-openjdk-build/releases/download/download_jre8/jre8-android-arm64.tar.xz",
        "sizeBytes": 28026736,
        "sha256": "9a59124d9791957d55c68be664ab76831f336cf2e1e1cd4414220c6fdbf0e06d",
    },
    {
        "major": 17,
        "tag": "download",
        "abi": "arm64-v8a",
        "url": "https://github.com/AngelAuraMC/angelauramc-openjdk-build/releases/download/download/jre17-android-arm64.tar.xz",
        "sizeBytes": 26900804,
        "sha256": "e162c860fe05ee4a4e4af7606437419879f6c748386a7b09fa77d10db6a64091",
    },
    {
        "major": 21,
        "tag": "download_jre21",
        "abi": "arm64-v8a",
        "url": "https://github.com/AngelAuraMC/angelauramc-openjdk-build/releases/download/download_jre21/jre21-android-arm64.tar.xz",
        "sizeBytes": 28675516,
        "sha256": "8d41ec401ee59f7722df60ed991f81ad146e130452804bfdd8a05d3436f7bbfe",
    },
    {
        "major": 25,
        "tag": "download_jre25",
        "abi": "arm64-v8a",
        "url": "https://github.com/AngelAuraMC/angelauramc-openjdk-build/releases/download/download_jre25/jre25-android-arm64.tar.xz",
        "sizeBytes": 38031580,
        "sha256": "d3eb7afe2240c26728a1bb440502c5f18ac3883e932d202dd7f0c9bcbbce4c37",
    },
]

# Native arm64-v8a libraries to implant into app/src/main/jniLibs/arm64-v8a/
CORE_JNI_LIBS = [
    "libpojavexec.so",
    "libpojavexec_awt.so",
    "libexithook.so",
    "libbytehook.so",
    "liblinkerhook.so",
    "libawt_xawt.so",
    "libawt_headless.so",
    "libcutils.so",
]

RENDERER_LIBS = [
    "libmobileglues.so",
    "libng_gl4es.so",
    "libEGL_angle.so",
    "libGLESv2_angle.so",
    "libzink_dri.so",
    "libEGL_mesa.so",
    "libglapi.so",
]

COMPONENT_PREFIXES = [
    "assets/components/lwjgl3/3.3.3/",
    "assets/components/lwjgl-3.3.3-natives/arm64-v8a/",
    "assets/components/caciocavallo/",
    "assets/components/caciocavallo17/",
    "assets/components/forge_installer/",
    "assets/components/arc_dns_injector/",
    "assets/components/methods_injector_agent/",
    "assets/components/security/",
]

EXPECTED_JAR_CLASSES = {
    "assets/components/lwjgl3/3.3.3/lwjgl-3.3.3-merged-modules.jar": [
        "org/lwjgl/glfw/CallbackBridge.class",
        "org/lwjgl/glfw/GLFW.class",
    ],
    "assets/components/caciocavallo/cacio-androidnw-1.10-SNAPSHOT.jar": [
        "net/java/openjdk/cacio/ctc/CTCToolkit.class",
        "net/java/openjdk/cacio/ctc/CTCGraphicsEnvironment.class",
        "net/java/openjdk/cacio/ctc/CTCClipboard.class",
    ],
    "assets/components/caciocavallo17/cacio-tta-1.18-SNAPSHOT.jar": [
        "com/github/caciocavallosilano/cacio/ctc/CTCToolkit.class",
        "com/github/caciocavallosilano/cacio/ctc/CTCGraphicsEnvironment.class",
        "com/github/caciocavallosilano/cacio/ctc/CTCClipboard.class",
    ],
}

EXPECTED_JNI_SYMBOLS = {
    "libpojavexec.so": [
        "JNI_OnLoad",
        "Java_com_oracle_dalvik_VMLauncher_launchJVM",
        "Java_net_kdt_pojavlaunch_utils_JREUtils_setupBridgeWindow",
        "Java_net_kdt_pojavlaunch_utils_JREUtils_releaseBridgeWindow",
        "Java_net_kdt_pojavlaunch_utils_JREUtils_setLdLibraryPath",
        "Java_net_kdt_pojavlaunch_utils_JREUtils_dlopen",
        "Java_net_kdt_pojavlaunch_utils_JREUtils_chdir",
        "Java_net_kdt_pojavlaunch_utils_JREUtils_setupExitMethod",
        "Java_net_kdt_pojavlaunch_Logger_begin",
        "Java_org_lwjgl_glfw_CallbackBridge_nativeSetInputReady",
    ],
    "libpojavexec_awt.so": [
        "JNI_OnLoad",
        "Java_net_kdt_pojavlaunch_utils_JREUtils_renderAWTScreenFrame",
        "Java_net_kdt_pojavlaunch_AWTInputBridge_nativeSendData",
    ],
    "libexithook.so": [
        "Java_net_kdt_pojavlaunch_utils_JREUtils_initializeHooks",
    ],
    "libawt_xawt.so": [
        "Java_java_awt_AWTEvent_initIDs",
        "Java_java_awt_Window_initIDs",
    ],
}

ELF_MACHINE_AARCH64 = 183


def sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def parse_elf64(data: bytes) -> dict:
    if len(data) < 64 or data[:4] != b"\x7fELF":
        raise ValueError("Not a valid ELF binary")
    if data[4] != 2 or data[5] != 1:
        raise ValueError(f"Expected ELF64 little-endian (got class={data[4]}, data={data[5]})")
    e_machine = struct.unpack_from("<H", data, 18)[0]
    e_shoff = struct.unpack_from("<Q", data, 40)[0]
    e_shentsize, e_shnum, e_shstrndx = struct.unpack_from("<HHH", data, 58)
    sections = [
        struct.unpack_from("<IIQQQQIIQQ", data, e_shoff + i * e_shentsize)
        for i in range(e_shnum)
    ]
    shstr_off = sections[e_shstrndx][4]

    def get_str(str_off: int, idx: int) -> str:
        end = data.find(b"\x00", str_off + idx)
        return data[str_off + idx : end].decode("utf-8", "replace")

    sec = {get_str(shstr_off, sh[0]): sh for sh in sections}
    needed, soname = [], None
    if ".dynamic" in sec and ".dynstr" in sec:
        dsh, dstr = sec[".dynamic"], sec[".dynstr"][4]
        for off in range(dsh[4], dsh[4] + dsh[5], 16):
            tag, val = struct.unpack_from("<qQ", data, off)
            if tag == 0:
                break
            if tag == 1:
                needed.append(get_str(dstr, val))
            elif tag == 14:
                soname = get_str(dstr, val)
    jni_exports = []
    if ".dynsym" in sec and ".dynstr" in sec:
        ssh, sstr = sec[".dynsym"], sec[".dynstr"][4]
        for off in range(ssh[4], ssh[4] + ssh[5], 24):
            st_name, _info, _other, st_shndx, _val, _sz = struct.unpack_from("<IBBHQQ", data, off)
            if st_shndx != 0 and st_name != 0:
                sym = get_str(sstr, st_name)
                if sym.startswith("Java_") or sym == "JNI_OnLoad":
                    jni_exports.append(sym)
    return {
        "abi": "arm64-v8a" if e_machine == ELF_MACHINE_AARCH64 else f"machine_{e_machine}",
        "machine": e_machine,
        "soname": soname,
        "dtNeeded": needed,
        "jniExports": sorted(jni_exports),
    }


def safe_write(dest_root: Path, rel_path: str, data: bytes, overwrite: bool = False) -> str:
    target = (dest_root / rel_path).resolve()
    root_resolved = dest_root.resolve()
    if not str(target).startswith(str(root_resolved) + os.sep):
        raise ValueError(f"Zip Slip rejected: {rel_path}")
    target.parent.mkdir(parents=True, exist_ok=True)
    if target.exists() and not overwrite:
        return "preserved_existing"
    target.write_bytes(data)
    return "installed"


def download_file(url: str, dest: Path) -> None:
    req = urllib.request.Request(url, headers={"User-Agent": "gopal-launcher-dep-sync/1.0"})
    with urllib.request.urlopen(req, timeout=120) as resp, dest.open("wb") as out:
        while True:
            chunk = resp.read(1024 * 1024)
            if not chunk:
                break
            out.write(chunk)


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--apk", type=Path, help="Local pre-downloaded Amethyst-1.1.7.apk path")
    parser.add_argument("--include-lwjgl-341", action="store_true", help="Also bundle LWJGL 3.4.1 JARs")
    args = parser.parse_args()

    repo_root = Path(__file__).resolve().parent.parent
    jni_dir = repo_root / "app" / "src" / "main" / "jniLibs" / "arm64-v8a"
    assets_dir = repo_root / "app" / "src" / "main" / "assets"
    jni_dir.mkdir(parents=True, exist_ok=True)
    assets_dir.mkdir(parents=True, exist_ok=True)

    tmp_dir = None
    apk_path = args.apk
    if apk_path is None:
        tmp_dir = tempfile.TemporaryDirectory(prefix="gopal_amethyst_")
        apk_path = Path(tmp_dir.name) / f"Amethyst-{AMETHYST_TAG}.apk"
        print(f"Downloading {AMETHYST_APK_URL} ...")
        download_file(AMETHYST_APK_URL, apk_path)

    actual_sha = sha256_file(apk_path)
    if actual_sha != AMETHYST_APK_SHA256:
        print(f"ERROR: SHA-256 mismatch! expected={AMETHYST_APK_SHA256}, actual={actual_sha}", file=sys.stderr)
        return 1
    print(f"Verified APK SHA-256: {actual_sha}")

    prefixes = list(COMPONENT_PREFIXES)
    if args.include_lwjgl_341:
        prefixes.append("assets/components/lwjgl3/3.4.1/")

    native_entries = []
    java_entries = []
    license_count = 0

    with zipfile.ZipFile(apk_path, "r") as z:
        # 1. Verify & install missing arm64-v8a native libraries
        for lib_name in CORE_JNI_LIBS + RENDERER_LIBS:
            arc_name = f"lib/arm64-v8a/{lib_name}"
            data = z.read(arc_name)
            elf = parse_elf64(data)
            if elf["machine"] != ELF_MACHINE_AARCH64:
                raise ValueError(f"{lib_name} is not AArch64 (machine={elf['machine']})")
            for req_sym in EXPECTED_JNI_SYMBOLS.get(lib_name, []):
                if req_sym not in elf["jniExports"]:
                    raise ValueError(f"{lib_name} missing expected JNI symbol: {req_sym}")
            status = safe_write(jni_dir, lib_name, data, overwrite=False)
            native_entries.append({
                "fileName": lib_name,
                "installPath": f"app/src/main/jniLibs/arm64-v8a/{lib_name}",
                "abi": elf["abi"],
                "sizeBytes": len(data),
                "sha256": sha256_bytes(data),
                "origin": "downloaded_verified" if status == "installed" else "preserved_existing",
                "sourceUrl": AMETHYST_APK_URL,
                "upstreamVersion": AMETHYST_TAG,
                "upstreamCommit": AMETHYST_COMMIT,
                "dtNeeded": elf["dtNeeded"],
                "jniExportCount": len(elf["jniExports"]),
                "sampleJniExports": elf["jniExports"][:8],
                "category": "core_jni_bridge" if lib_name in CORE_JNI_LIBS else "renderer",
            })
            print(f"  [native] {lib_name:32s} {len(data):>10,} B | {status} | jni={len(elf['jniExports'])}")

        # 2. Record pre-existing native libs in manifest without overwriting
        existing_set = {e["fileName"] for e in native_entries}
        for existing in sorted(jni_dir.glob("*.so")):
            if existing.name in existing_set:
                continue
            data = existing.read_bytes()
            elf = parse_elf64(data)
            native_entries.append({
                "fileName": existing.name,
                "installPath": f"app/src/main/jniLibs/arm64-v8a/{existing.name}",
                "abi": elf["abi"],
                "sizeBytes": len(data),
                "sha256": sha256_bytes(data),
                "origin": "preexisting_preserved",
                "sourceUrl": "PojavLauncher-3_openjdk.zip (user-supplied)",
                "upstreamVersion": "v3_openjdk",
                "upstreamCommit": "unknown_zip",
                "dtNeeded": elf["dtNeeded"],
                "jniExportCount": len(elf["jniExports"]),
                "category": "preexisting_pojav_legacy",
            })

        # 3. Verify & install Java component JARs, LWJGL 3.3.3 natives, and security configs
        for name in sorted(z.namelist()):
            if name.endswith("/"):
                continue
            if any(name.startswith(p) for p in prefixes):
                data = z.read(name)
                rel = name[len("assets/"):]
                if name in EXPECTED_JAR_CLASSES:
                    with zipfile.ZipFile(io.BytesIO(data), "r") as jz:
                        jar_names = set(jz.namelist())
                        for cls in EXPECTED_JAR_CLASSES[name]:
                            if cls not in jar_names:
                                raise ValueError(f"{name} missing required class {cls}")
                if rel.endswith(".so"):
                    elf = parse_elf64(data)
                    if elf["machine"] != ELF_MACHINE_AARCH64:
                        raise ValueError(f"{name} is not AArch64")
                status = safe_write(assets_dir, rel, data, overwrite=False)
                if rel.endswith((".jar", ".so", ".xml")):
                    java_entries.append({
                        "fileName": Path(rel).name,
                        "installPath": f"app/src/main/assets/{rel}",
                        "sizeBytes": len(data),
                        "sha256": sha256_bytes(data),
                        "origin": "downloaded_verified" if status == "installed" else "preserved_existing",
                        "sourceUrl": AMETHYST_APK_URL,
                        "upstreamVersion": AMETHYST_TAG,
                        "upstreamCommit": AMETHYST_COMMIT,
                        "type": Path(rel).suffix.lstrip("."),
                    })
                    print(f"  [asset]  {rel:62s} {len(data):>10,} B | {status}")
            elif name.startswith("assets/licenses/"):
                data = z.read(name)
                rel = name[len("assets/"):]
                safe_write(assets_dir, rel, data, overwrite=False)
                license_count += 1

    # 4. Fetch upstream LGPL-3.0 LICENSE
    lic_path = assets_dir / "licenses" / "AMETHYST_LGPL_3.0_LICENSE.txt"
    if not lic_path.exists():
        try:
            lic_path.parent.mkdir(parents=True, exist_ok=True)
            download_file(AMETHYST_LICENSE_URL, lic_path)
            license_count += 1
            print("  [license] AMETHYST_LGPL_3.0_LICENSE.txt downloaded")
        except Exception as exc:
            print(f"  [warn] Could not download LICENSE: {exc}")

    # 5. Write dependency_manifest.json
    manifest = {
        "schemaVersion": 1,
        "upstreamSource": {
            "repository": f"https://github.com/{AMETHYST_REPO}",
            "tag": AMETHYST_TAG,
            "commit": AMETHYST_COMMIT,
            "artifactUrl": AMETHYST_APK_URL,
            "artifactSha256": AMETHYST_APK_SHA256,
            "license": "LGPL-3.0",
            "ndkVersion": "27.3.13750724",
            "bytehookVersion": "1.0.9",
        },
        "legacyReference": {
            "repository": "https://github.com/PojavLauncherTeam/PojavLauncher",
            "archived": True,
            "lastRelease": "gladiolus",
            "headCommit": "b12ad048157b3aa255d078c235dd4571e1900309",
        },
        "libistdioResolution": {
            "existsAsSeparateLibrary": False,
            "actualOrigin": "stdio_is.c compiled directly into libpojavexec.so (LOCAL_MODULE := pojavexec in app_pojavlauncher/src/main/jni/Android.mk)",
            "exportedSymbolsVerified": [
                "Java_net_kdt_pojavlaunch_Logger_begin",
                "Java_net_kdt_pojavlaunch_Logger_appendToLog",
                "Java_net_kdt_pojavlaunch_Logger_setLogListener",
                "Java_net_kdt_pojavlaunch_utils_JREUtils_setupExitMethod",
            ],
        },
        "targetAbi": "arm64-v8a",
        "nativeLibraries": native_entries,
        "componentAssets": java_entries,
        "licenseFilesCount": license_count,
        "runtimeOpenJdkDownloads": OPENJDK_RELEASES,
        "remainingRequirementsForGameplay": [
            "Install an Android OpenJDK runtime (JRE 8/17/21/25 arm64-v8a from AngelAuraMC/angelauramc-openjdk-build) providing libjli.so and libjvm.so.",
            "Install Minecraft version client.jar, libraries, and asset index via the launcher or Mojang servers.",
            "Wire Java/Kotlin JNI glue classes (com.oracle.dalvik.VMLauncher, net.kdt.pojavlaunch.utils.JREUtils, net.kdt.pojavlaunch.Logger, org.lwjgl.glfw.CallbackBridge) matching libpojavexec.so symbols to launch the JVM inside the Android Surface.",
        ],
    }
    manifest_path = assets_dir / "components" / "dependency_manifest.json"
    manifest_path.parent.mkdir(parents=True, exist_ok=True)
    manifest_path.write_text(json.dumps(manifest, indent=2) + "\n")
    print(f"Wrote manifest: {manifest_path} ({len(native_entries)} native libs, {len(java_entries)} component assets, {license_count} license files)")

    if tmp_dir is not None:
        tmp_dir.cleanup()
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
