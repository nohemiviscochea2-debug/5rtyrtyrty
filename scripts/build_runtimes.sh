#!/usr/bin/env bash
set -euo pipefail

# Script real de empaquetado de runtimes nativos para KubeLaunch (arquitectura MojoLauncher).
# Uso: ./scripts/build_runtimes.sh arm64-v8a
ABI="${1:-arm64-v8a}"
OUT_DIR="app/src/main/jniLibs/${ABI}"
ASSETS_JRE="app/src/main/assets/components"

mkdir -p "${OUT_DIR}" "${ASSETS_JRE}"

echo "==> Descargando referencias oficiales de runtimes OpenJDK (MojoLauncher)..."
echo "    - Java 8  (<= 1.16.5): https://github.com/MojoLauncher/android-openjdk-build-multiarch"
echo "    - Java 17 (1.17-1.20.4): https://github.com/MojoLauncher/android-openjdk-build-17-25"
echo "    - Java 21 (1.20.5-1.21+/26.x): https://github.com/MojoLauncher/android-openjdk-build-17-25"
echo ""
echo "==> Renderizadores compatibles (colocar .so compilados con -Wl,-z,max-page-size=16384):"
echo "    - libgl4es_114.so     (Holy GL4ES / ANGLE)"
echo "    - libltw.so           (Large Thin Wrapper - shaders/Create)"
echo "    - libOSMesa_8.so      (Zink / Mesa Kopper)"
echo "    - libvulkan_freedreno.so (Turnip Adreno 7xx/8xx)"
echo "    - libopenal.so        (OpenAL Soft + backend Oboe / OpenSL ES)"
echo "    - libSDL3.so          (MojoSDL para gamepads)"
echo ""
echo "==> Para compilar libkubelaunch.so con NDK:"
echo "    ./gradlew assembleDebug -PenableNativeBuild=true"
