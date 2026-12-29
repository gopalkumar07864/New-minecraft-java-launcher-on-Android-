#!/usr/bin/env bash
# Reproducible local Android NDK build script for GOPAL GAME'S JNI bridge sources.
# Use this ONLY on a workstation with Android Studio / Android NDK r27.3.13750724 installed
# when modifying the C/H sources in app/src/main/jni/.
#
# For normal builds, verified prebuilt arm64-v8a binaries from AngelAuraMC/Amethyst-Android
# v1.1.7 are already packaged in app/src/main/jniLibs/arm64-v8a/.

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "${SCRIPT_DIR}/.." && pwd)"
JNI_DIR="${ROOT_DIR}/app/src/main/jni"
OUT_BASE="${ROOT_DIR}/app/src/main/jniLibs"
NDK_DIR="${ANDROID_NDK_HOME:-${ANDROID_SDK_ROOT:-}/ndk/27.3.13750724}"
ABIS="${1:-arm64-v8a}"

if [[ ! -x "${NDK_DIR}/ndk-build" ]]; then
  echo "ERROR: Android NDK 27.3.13750724 not found at ${NDK_DIR}" >&2
  echo "Install it via Android Studio SDK Manager or set ANDROID_NDK_HOME." >&2
  exit 1
fi

echo "Building PojavLauncher/Amethyst JNI bridge for ABI(s): ${ABIS}"
echo "Using NDK: ${NDK_DIR}"

"${NDK_DIR}/ndk-build" \
  -C "${JNI_DIR}" \
  -j"$(nproc 2>/dev/null || echo 4)" \
  APP_ABI="${ABIS}" \
  NDK_LIBS_OUT="${OUT_BASE}" \
  NDK_OUT="${ROOT_DIR}/build/ndk-obj"

echo "Build complete. Generated libraries under ${OUT_BASE}/"
echo "Note: libexithook.so requires com.bytedance:bytehook:1.0.9 prefab headers/libbytehook.so."
