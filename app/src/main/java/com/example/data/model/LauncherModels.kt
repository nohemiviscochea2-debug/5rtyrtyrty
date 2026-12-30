package com.example.data.model

import java.nio.charset.StandardCharsets
import java.util.UUID

enum class ModLoaderType(val displayName: String, val badgeColorKey: String) {
    VANILLA("Vanilla", "emerald"),
    FABRIC("Fabric", "cyan"),
    FORGE("Forge", "amber"),
    NEOFORGE("NeoForge", "amber"),
    OPTIFINE("OptiFine", "emerald")
}

enum class RendererBackend(
    val id: String,
    val displayName: String,
    val shortName: String,
    val soFileName: String,
    val description: String,
    val envVars: Map<String, String>
) {
    HOLY_GL4ES(
        id = "holy_gl4es",
        displayName = "Holy GL4ES (GLES / ANGLE)",
        shortName = "Holy GL4ES",
        soFileName = "libgl4es_114.so",
        description = "Traduce OpenGL 2.x a OpenGL ES. Máxima compatibilidad general y bajo consumo.",
        envVars = mapOf(
            "LIBGL_ES" to "2",
            "LIBGL_MIPMAP" to "3",
            "LIBGL_NORMALIZE" to "1",
            "LIBGL_USE_MC_COLOR" to "1"
        )
    ),
    LTW(
        id = "ltw",
        displayName = "LTW (Large Thin Wrapper)",
        shortName = "LTW",
        soFileName = "libltw.so",
        description = "Soporte moderno para shaders, Create y Minecraft 1.20.5+ / 1.21+.",
        envVars = mapOf(
            "POJAV_RENDERER" to "ltw",
            "MESA_GL_VERSION_OVERRIDE" to "3.2"
        )
    ),
    FREEDRENO_TURNIP(
        id = "turnip",
        displayName = "Freedreno / Turnip (Vulkan)",
        shortName = "Turnip",
        soFileName = "libvulkan_freedreno.so",
        description = "Driver Vulkan abierto para GPUs Qualcomm Adreno 5xx/7xx/8xx.",
        envVars = mapOf(
            "GALLIUM_DRIVER" to "zink",
            "MESA_LOADER_DRIVER_OVERRIDE" to "zink",
            "TU_DEBUG" to "noconform"
        )
    ),
    ZINK(
        id = "zink",
        displayName = "Zink (OpenGL sobre Vulkan)",
        shortName = "Zink",
        soFileName = "libOSMesa_8.so",
        description = "OpenGL de escritorio sobre Vulkan via Mesa Kopper (compatible con Mali legado).",
        envVars = mapOf(
            "GALLIUM_DRIVER" to "zink",
            "MESA_GL_VERSION_OVERRIDE" to "4.6",
            "MESA_GLSL_VERSION_OVERRIDE" to "460"
        )
    ),
    VIRGL(
        id = "virgl",
        displayName = "VirGL (Chromebook / x86)",
        shortName = "VirGL",
        soFileName = "libvirglrenderer.so",
        description = "Renderizador acelerado orientado a ChromeOS y emuladores x86_64.",
        envVars = mapOf(
            "GALLIUM_DRIVER" to "virpipe",
            "MESA_GL_VERSION_OVERRIDE" to "4.0"
        )
    );

    companion object {
        fun fromId(id: String): RendererBackend =
            entries.firstOrNull { it.id == id } ?: HOLY_GL4ES
    }
}

enum class AudioBackend(val id: String, val displayName: String, val envValue: String) {
    OBOE("oboe", "Oboe (Baja latencia)", "oboe"),
    OPENSL("opensl", "OpenSL ES (Respaldo)", "opensl");

    companion object {
        fun fromId(id: String): AudioBackend =
            entries.firstOrNull { it.id == id } ?: OBOE
    }
}

data class JavaRuntimeSpec(
    val id: String,
    val majorVersion: Int,
    val displayName: String,
    val recommendedFor: String,
    val repoUrl: String,
    val installDirName: String
) {
    companion object {
        val CATALOG = listOf(
            JavaRuntimeSpec(
                id = "jre-8",
                majorVersion = 8,
                displayName = "OpenJDK 8 (Android)",
                recommendedFor = "Minecraft rd-132211 hasta 1.16.5",
                repoUrl = "https://github.com/MojoLauncher/android-openjdk-build-multiarch",
                installDirName = "jre8"
            ),
            JavaRuntimeSpec(
                id = "jre-17",
                majorVersion = 17,
                displayName = "OpenJDK 17 (Android)",
                recommendedFor = "Minecraft 1.17 hasta 1.20.4",
                repoUrl = "https://github.com/MojoLauncher/android-openjdk-build-17-25",
                installDirName = "jre17"
            ),
            JavaRuntimeSpec(
                id = "jre-21",
                majorVersion = 21,
                displayName = "OpenJDK 21 (Android)",
                recommendedFor = "Minecraft 1.20.5, 1.21.x y snapshots 26.x",
                repoUrl = "https://github.com/MojoLauncher/android-openjdk-build-17-25",
                installDirName = "jre21"
            )
        )

        fun recommendedForVersion(mcVersion: String): JavaRuntimeSpec {
            val clean = mcVersion.trim()
            val parts = clean.split(".").mapNotNull { it.takeWhile { c -> c.isDigit() }.toIntOrNull() }
            if (clean.startsWith("26.") || clean.startsWith("25.")) return CATALOG[2]
            if (parts.size >= 2 && parts[0] == 1) {
                val minor = parts[1]
                val patch = parts.getOrNull(2) ?: 0
                return when {
                    minor >= 21 || (minor == 20 && patch >= 5) -> CATALOG[2]
                    minor >= 17 -> CATALOG[1]
                    else -> CATALOG[0]
                }
            }
            return CATALOG[2]
        }

        fun byId(id: String): JavaRuntimeSpec =
            CATALOG.firstOrNull { it.id == id } ?: CATALOG[2]
    }
}

object OfflineUuidGenerator {
    private val USERNAME_REGEX = Regex("^[a-zA-Z0-9_]{3,16}$")

    fun isValidUsername(username: String): Boolean = USERNAME_REGEX.matches(username)

    /**
     * Genera exactamente el mismo UUID v3 determinista que Minecraft Java Edition
     * en servidores y mundos offline: UUID.nameUUIDFromBytes("OfflinePlayer:<user>".getBytes(UTF_8)).
     */
    fun generate(username: String): String {
        val raw = "OfflinePlayer:${username.trim()}".toByteArray(StandardCharsets.UTF_8)
        return UUID.nameUUIDFromBytes(raw).toString()
    }
}

data class TouchControlButton(
    val id: String,
    val label: String,
    val glfwKey: Int,
    val isMouseButton: Boolean = false,
    val xFraction: Float,
    val yFraction: Float,
    val sizeDp: Float = 56f
)

object DefaultTouchLayout {
    // Códigos reales GLFW3 (usados por LWJGL3 y lwjgl2-glfw)
    const val GLFW_KEY_W = 87
    const val GLFW_KEY_A = 65
    const val GLFW_KEY_S = 83
    const val GLFW_KEY_D = 68
    const val GLFW_KEY_SPACE = 32
    const val GLFW_KEY_LEFT_SHIFT = 340
    const val GLFW_KEY_E = 69
    const val GLFW_KEY_Q = 81
    const val GLFW_KEY_ESCAPE = 256
    const val GLFW_KEY_F3 = 292
    const val GLFW_MOUSE_BUTTON_LEFT = 0
    const val GLFW_MOUSE_BUTTON_RIGHT = 1

    val defaultButtons = listOf(
        TouchControlButton("w", "W", GLFW_KEY_W, false, 0.14f, 0.56f, 54f),
        TouchControlButton("a", "A", GLFW_KEY_A, false, 0.06f, 0.70f, 54f),
        TouchControlButton("s", "S", GLFW_KEY_S, false, 0.14f, 0.82f, 54f),
        TouchControlButton("d", "D", GLFW_KEY_D, false, 0.22f, 0.70f, 54f),
        TouchControlButton("shift", "AG", GLFW_KEY_LEFT_SHIFT, false, 0.14f, 0.70f, 48f),
        TouchControlButton("inv", "INV", GLFW_KEY_E, false, 0.50f, 0.86f, 54f),
        TouchControlButton("jump", "⇪", GLFW_KEY_SPACE, false, 0.84f, 0.78f, 62f),
        TouchControlButton("atk", "PRI", GLFW_MOUSE_BUTTON_LEFT, true, 0.76f, 0.58f, 58f),
        TouchControlButton("use", "SEC", GLFW_MOUSE_BUTTON_RIGHT, true, 0.88f, 0.50f, 58f),
        TouchControlButton("esc", "ESC", GLFW_KEY_ESCAPE, false, 0.06f, 0.10f, 48f),
        TouchControlButton("f3", "F3", GLFW_KEY_F3, false, 0.15f, 0.10f, 48f),
        TouchControlButton("drop", "Q", GLFW_KEY_Q, false, 0.90f, 0.26f, 48f)
    )
}

data class LauncherSettings(
    val globalRendererId: String = RendererBackend.HOLY_GL4ES.id,
    val resolutionScalePercent: Int = 75,
    val maxFps: Int = 60,
    val allocatedRamMb: Int = 2048,
    val audioBackendId: String = AudioBackend.OBOE.id,
    val mouseSensitivity: Float = 1.0f,
    val controlsOpacity: Float = 0.72f,
    val prefer16KbCheck: Boolean = true,
    val activeAccountId: Long = 0L,
    val activeInstanceId: Long = 0L
)
