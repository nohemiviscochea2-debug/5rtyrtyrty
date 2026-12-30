# KubeLaunch — Arquitectura Nativa (Equivalente a MojoLauncher)

Aplicación Android escrita en **Kotlin + Jetpack Compose (Material 3) + C/NDK (JNI)** diseñada para descargar los artefactos oficiales de **Minecraft: Java Edition**, gestionar cuentas locales **offline (UUID v3)** e instancias aisladas, y enlazar **OpenJDK compilado para Android** con renderizadores OpenGL/Vulkan reales.

## 1. Capas de la arquitectura

1. **Interfaz Android (`app/src/main/java/com/example/ui/`)**
   - `HomeScreen`: selector de instancia/cuenta offline, hero banner, botón **JUGAR** con barra de progreso real SHA-1, telemetría de renderizador/Java/RAM y estado del puente nativo JNI.
   - `InstancesScreen`: CRUD de instancias aisladas (`.minecraft` independiente en `filesDir/instances/<folder>`), selección de loader (Vanilla, Fabric, Forge, NeoForge, OptiFine), selector real del manifiesto de Mojang e importación SAF `.mrpack` / `.zip`.
   - `AccountsScreen`: CRUD completo de cuentas locales offline con validación `[a-zA-Z0-9_]{3,16}`, generación de **UUID v3 determinista** (`UUID.nameUUIDFromBytes("OfflinePlayer:<user>".toByteArray(UTF_8))`), avatar local vía Android Photo Picker y proveedor desacoplado (`AccountProvider`).
   - `SettingsScreen`: selector modular de renderizadores (`Holy GL4ES`, `LTW`, `Freedreno/Turnip`, `Zink`, `VirGL`), escala de resolución (`50%–100%`), límite FPS, gestor de runtimes OpenJDK (Java 8/17/21), slider inteligente de RAM (`ActivityManager.MemoryInfo`), audio (`Oboe` / `OpenSL ES`), sensibilidad, opacidad global y verificación 16 KB.
   - `ControlsEditorScreen`: editor drag-and-drop de botones GLFW persistidos en JSON (DataStore).
   - `GameActivity`: `SurfaceView` real -> `ANativeWindow` vía JNI, controles táctiles GLFW superpuestos, consola en vivo `latestlog.txt` con filtros INFO/WARN/ERROR y analizador determinista de fallos (`CrashAnalyzer`).

2. **Motor real de descargas y ejecución (`core/`)**
   - `MojangDownloader.kt`: consulta `https://launchermeta.mojang.com/mc/game/version_manifest_v2.json`, filtra librerías por reglas `linux`/`android`, descarga concurrente con `Semaphore`, reanudación HTTP `Range` (`.part`), reintentos y verificación **SHA-1** en streaming.
   - `ModpackImporter.kt`: inspección segura contra Zip-Slip de `modrinth.index.json` (`.mrpack`) y `manifest.json` (`.zip`).
   - `RuntimeManager.kt`: inspección real de `libjli.so`/`libjvm.so`, RAM física/disponible e importación SAF.
   - `LaunchCoordinator.kt`: prepara variables de entorno (`HOME`, `TMPDIR`, `JAVA_HOME`, `LD_LIBRARY_PATH`, `LIBGL_ES`, `LIBGL_MIPMAP`, `MESA_GL_VERSION_OVERRIDE`, `ALSOFT_DRIVERS`) e inyecta los argumentos offline exactos (`--username`, `--uuid`, `--accessToken 0`, `--userType legacy`).

3. **Capa nativa C/NDK (`app/src/main/cpp/`)**
   - `CMakeLists.txt`: bandera obligatoria `-Wl,-z,max-page-size=16384` para páginas de **16 KB** (Android 15+).
   - `launcher_jni.c`: `dlopen` de renderizador + `libjli.so` (`JLI_Launch`) con fallback a `libjvm.so` (`JNI_CreateJavaVM`), `setenv()` y redirección `pipe`/`dup2` de `stdout`/`stderr` hacia `latestlog.txt` y callback Kotlin.
   - `glfw_bridge.c`: `ANativeWindow_fromSurface`, sondeo EGL y cola circular thread-safe de eventos GLFW/LWJGL/MojoSDL.
   - `awt_bridge.c`: framebuffer compartido para diálogos AWT/Caciocavallo de instaladores `.jar`.

## 2. Compilación con NDK y empaquetado de runtimes

```bash
# 1) Compilar APK con el puente nativo JNI real (requiere NDK r27 y CMake 3.22.1)
./gradlew assembleDebug -PenableNativeBuild=true

# 2) Ver guía para empaquetar OpenJDK 8/17/21, GL4ES, LTW, Turnip, Zink, OpenAL Soft y MojoSDL
./scripts/build_runtimes.sh arm64-v8a
```

El flujo automatizado listo para GitHub Actions está en `.github/workflows/build-native-runtimes.yml`.

## 3. Nota de cumplimiento y honestidad técnica

- Este APK no incluye juegos falsos ni emulación simulada: si `libkubelaunch.so` o `libjli.so` aún no están presentes en el dispositivo/APK, la aplicación descarga y verifica con SHA-1 los archivos oficiales de Mojang y muestra el diagnóstico técnico real en la consola `latestlog.txt`.
- Usa únicamente permisos normales (`INTERNET` y `ACCESS_NETWORK_STATE`), Android Photo Picker para avatares y SAF (`OpenDocument`) para `.mrpack`/`.zip`/JDK.
