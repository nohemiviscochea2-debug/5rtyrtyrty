package com.example.core.logs

data class CrashDiagnosis(
    val title: String,
    val summary: String,
    val recommendations: List<String>,
    val severity: LogLevel = LogLevel.ERROR
)

/**
 * Analizador determinista de fallos basado en patrones reales de logs de Minecraft / OpenJDK / EGL.
 * No usa respuestas inventadas ni mocks: inspecciona líneas reales de latestlog.txt.
 */
object CrashAnalyzer {

    fun analyze(entries: List<LogEntry>): CrashDiagnosis? {
        if (entries.isEmpty()) return null
        val fullText = entries.joinToString("\n") { "${it.tag}: ${it.message}" }

        return when {
            fullText.contains("libkubelaunch.so", ignoreCase = true) &&
                fullText.contains("no está empaquetada", ignoreCase = true) -> CrashDiagnosis(
                title = "Puente nativo NDK no compilado",
                summary = "Este APK se compiló sin Android NDK/CMake activo, por lo que libkubelaunch.so no está presente para invocar libjli.so.",
                recommendations = listOf(
                    "Compila el proyecto con ./gradlew assembleDebug -PenableNativeBuild=true (Android Studio o GitHub Actions incluido).",
                    "Verifica que la bandera -Wl,-z,max-page-size=16384 se aplique para compatibilidad con Android 15+."
                ),
                severity = LogLevel.WARN
            )

            fullText.contains("libjli.so", ignoreCase = true) &&
                (fullText.contains("No se encontró", ignoreCase = true) ||
                    fullText.contains("ausente", ignoreCase = true)) -> CrashDiagnosis(
                title = "Falta el runtime OpenJDK en el dispositivo",
                summary = "No se localizó libjli.so ni libjvm.so dentro del directorio del runtime asignado.",
                recommendations = listOf(
                    "Ve a Ajustes → Java y Memoria e importa el tarball de OpenJDK para tu ABI (Java 8, 17 o 21).",
                    "Usa Java 8 para 1.16.5 o inferior, Java 17 para 1.17–1.20.4 y Java 21 para 1.20.5+ / 1.21.x."
                ),
                severity = LogLevel.WARN
            )

            fullText.contains("OutOfMemoryError", ignoreCase = true) ||
                fullText.contains("SIGKILL", ignoreCase = true) ||
                fullText.contains("Cannot allocate memory", ignoreCase = true) -> CrashDiagnosis(
                title = "Memoria RAM insuficiente (OOM)",
                summary = "La JVM alcanzó el límite de heap o el sistema Android cerró el proceso por exceso de memoria.",
                recommendations = listOf(
                    "Reduce la RAM asignada en Ajustes usando el valor seguro recomendado según tu teléfono.",
                    "Cierra aplicaciones en segundo plano o prueba con menos mods pesados."
                )
            )

            fullText.contains("UnsupportedClassVersionError", ignoreCase = true) ||
                fullText.contains("compiled by a more recent version of the Java Runtime", ignoreCase = true) -> CrashDiagnosis(
                title = "Versión de Java incompatible",
                summary = "La versión de Minecraft o de un mod requiere una versión más reciente de OpenJDK.",
                recommendations = listOf(
                    "Cambia el runtime de la instancia a OpenJDK 21 (para 1.20.5+) o OpenJDK 17 (para 1.17–1.20.4)."
                )
            )

            fullText.contains("EGL", ignoreCase = true) &&
                (fullText.contains("ERROR", ignoreCase = true) || fullText.contains("fail", ignoreCase = true)) ||
                fullText.contains("GLFW error", ignoreCase = true) -> CrashDiagnosis(
                title = "Error del renderizador OpenGL / EGL",
                summary = "El backend gráfico seleccionado no pudo inicializar el contexto OpenGL requerido por el juego.",
                recommendations = listOf(
                    "Cambia el renderizador a Holy GL4ES para máxima compatibilidad.",
                    "Si usas Adreno 7xx/8xx prueba Turnip o LTW; en GPUs Mali evita Turnip y usa GL4ES o Zink legado."
                )
            )

            fullText.contains("DuplicateModsFoundException", ignoreCase = true) ||
                fullText.contains("ModResolutionException", ignoreCase = true) -> CrashDiagnosis(
                title = "Conflicto o mods duplicados",
                summary = "El cargador de mods (Fabric/Forge/NeoForge) detectó dependencias incompatibles o archivos .jar duplicados.",
                recommendations = listOf(
                    "Revisa la carpeta mods/ de la instancia aislada y elimina versiones duplicadas.",
                    "Confirma que cada mod coincida con la versión exacta de Minecraft y del loader."
                )
            )

            else -> null
        }
    }
}
