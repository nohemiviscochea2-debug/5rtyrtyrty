package com.example.core.launch

import com.example.core.accounts.LocalOfflineAccountProvider
import com.example.core.download.DownloadProgress
import com.example.core.download.MojangDownloader
import com.example.core.download.VersionDownloadPlan
import com.example.core.logs.LogBus
import com.example.core.logs.LogLevel
import com.example.core.runtime.RuntimeManager
import com.example.data.local.AccountEntity
import com.example.data.local.InstanceEntity
import com.example.data.model.AudioBackend
import com.example.data.model.JavaRuntimeSpec
import com.example.data.model.LauncherSettings
import com.example.data.model.RendererBackend
import com.example.nativebridge.NativeLauncherBridge
import com.example.nativebridge.NativeLoadStatus
import com.example.nativebridge.NativeLogCallback
import java.io.File

data class LaunchConfiguration(
    val instance: InstanceEntity,
    val account: AccountEntity,
    val renderer: RendererBackend,
    val audioBackend: AudioBackend,
    val runtimeSpec: JavaRuntimeSpec,
    val javaHomeDir: File,
    val gameDir: File,
    val logFile: File,
    val envVars: Map<String, String>,
    val jvmAndGameArgs: List<String>,
    val commandPreview: String
)

sealed interface LaunchPreparationResult {
    data class ReadyForJvm(
        val config: LaunchConfiguration,
        val plan: VersionDownloadPlan
    ) : LaunchPreparationResult

    data class NeedsNativeRuntime(
        val config: LaunchConfiguration,
        val plan: VersionDownloadPlan?,
        val reason: String
    ) : LaunchPreparationResult

    data class Failed(
        val errorMessage: String
    ) : LaunchPreparationResult
}

/**
 * Coordinador real de preparación y lanzamiento (equivalente al flujo de LaunchActivity en MojoLauncher):
 * 1) Descarga manifiesto oficial de Mojang y verifica SHA-1 de client.jar, librerías y assets.
 * 2) Prepara el entorno real (HOME, TMPDIR, JAVA_HOME, LD_LIBRARY_PATH, LIBGL_*, ALSOFT_DRIVERS).
 * 3) Inyecta argumentos offline exactos (--username, --uuid v3, --accessToken 0, --userType legacy).
 * 4) Valida la presencia real de libkubelaunch.so y libjli.so antes de invocar la JVM.
 */
class LaunchCoordinator(
    private val runtimeManager: RuntimeManager,
    private val downloader: MojangDownloader,
    private val accountProvider: LocalOfflineAccountProvider,
    private val logBus: LogBus
) {
    @Volatile
    var activeLaunchConfig: LaunchConfiguration? = null
        private set

    suspend fun prepareLaunch(
        instance: InstanceEntity,
        account: AccountEntity,
        settings: LauncherSettings,
        downloadAssets: Boolean,
        onProgress: (DownloadProgress) -> Unit
    ): LaunchPreparationResult {
        val gameDir = runtimeManager.getInstanceDir(instance.folderName)
        val logFile = runtimeManager.getInstanceLogFile(instance.folderName)
        logBus.bindFile(logFile, reset = true)

        val renderer = RendererBackend.fromId(instance.rendererId.ifBlank { settings.globalRendererId })
        val audio = AudioBackend.fromId(settings.audioBackendId)
        val runtimeSpec = JavaRuntimeSpec.byId(instance.javaRuntimeId)
        val javaHome = File(runtimeManager.runtimesRoot, runtimeSpec.installDirName)

        logBus.log(LogLevel.INFO, "KubeLaunch", "Preparando instancia '${instance.name}' (${instance.minecraftVersion} / ${instance.loaderType})")
        logBus.log(LogLevel.INFO, "Cuenta", "Perfil local: ${account.username} | UUID v3: ${account.uuidOffline}")
        logBus.log(LogLevel.INFO, "Entorno", "Renderizador: ${renderer.displayName} | Audio: ${audio.displayName} | Runtime: ${runtimeSpec.displayName}")

        // 1. Obtener manifiesto oficial de Mojang
        onProgress(
            DownloadProgress("Consultando manifiesto oficial de Mojang…", "version_manifest_v2.json", 0, 1, 0L, 0.05f)
        )
        val manifestResult = downloader.fetchVersionManifest()
        val manifest = manifestResult.getOrElse { err ->
            logBus.log(LogLevel.ERROR, "Descarga", "Error consultando Mojang: ${err.message}")
            return LaunchPreparationResult.Failed("No se pudo conectar con launchermeta.mojang.com: ${err.message}")
        }

        val entry = manifest.versions.firstOrNull { it.id == instance.minecraftVersion }
            ?: run {
                val msg = "Versión '${instance.minecraftVersion}' no encontrada en version_manifest_v2.json (última estable: ${manifest.latestRelease})"
                logBus.log(LogLevel.ERROR, "Descarga", msg)
                return LaunchPreparationResult.Failed(msg)
            }

        // 2. Construir plan real de descarga (client.jar + librerías Linux/Android + índice/assets)
        onProgress(
            DownloadProgress("Analizando JSON y librerías de ${entry.id}…", "${entry.id}.json", 0, 1, 0L, 0.12f)
        )
        val plan = downloader.buildDownloadPlan(
            entry = entry,
            includeAssets = downloadAssets,
            maxAssetObjectsForPreviewCheck = if (downloadAssets) 64 else 0
        ).getOrElse { err ->
            logBus.log(LogLevel.ERROR, "Descarga", "Error preparando plan: ${err.message}")
            return LaunchPreparationResult.Failed("Error leyendo JSON de ${entry.id}: ${err.message}")
        }

        logBus.log(
            LogLevel.INFO,
            "Descarga",
            "Plan SHA-1 listo: ${plan.artifacts.size} archivos | MainClass: ${plan.mainClass} | Java requerido: ${plan.javaMajorRequired}"
        )

        // 3. Descarga real concurrente con verificación SHA-1
        val dlResult = downloader.downloadPlan(plan) { progress ->
            onProgress(progress)
        }
        if (dlResult.isFailure) {
            val err = dlResult.exceptionOrNull()
            logBus.log(LogLevel.ERROR, "Descarga", "Error descargando artefactos: ${err?.message}")
            return LaunchPreparationResult.Failed("Descarga interrumpida: ${err?.message}")
        }
        logBus.log(LogLevel.INFO, "SHA-1", "Verificados ${dlResult.getOrNull()} archivos reales en ${runtimeManager.sharedMinecraftRoot.absolutePath}")

        // 4. Construir entorno real y argumentos exactos de la JVM y Minecraft
        val envVars = buildEnvironmentVariables(
            javaHome = javaHome,
            gameDir = gameDir,
            renderer = renderer,
            audio = audio,
            nativeDir = runtimeManager.runtimesRoot
        )
        val args = buildJvmAndGameArguments(
            instance = instance,
            account = account,
            plan = plan,
            settings = settings,
            gameDir = gameDir
        )

        val config = LaunchConfiguration(
            instance = instance,
            account = account,
            renderer = renderer,
            audioBackend = audio,
            runtimeSpec = runtimeSpec,
            javaHomeDir = javaHome,
            gameDir = gameDir,
            logFile = logFile,
            envVars = envVars,
            jvmAndGameArgs = args,
            commandPreview = "java " + args.joinToString(" ")
        )
        activeLaunchConfig = config

        envVars.forEach { (k, v) ->
            logBus.log(LogLevel.INFO, "ENV", "$k=$v")
        }
        logBus.log(LogLevel.INFO, "CMD", config.commandPreview.take(400))

        // 5. Comprobación honesta y real de puente nativo + OpenJDK
        val nativeStatus = NativeLauncherBridge.status
        val runtimeStatus = runtimeManager.getRuntimeStatuses().firstOrNull { it.spec.id == runtimeSpec.id }

        if (nativeStatus is NativeLoadStatus.Unavailable) {
            val reason = "libkubelaunch.so no está empaquetada en este APK (${nativeStatus.reason})."
            logBus.log(LogLevel.WARN, "NDK", reason)
            return LaunchPreparationResult.NeedsNativeRuntime(config, plan, reason)
        }
        if (runtimeStatus == null || !runtimeStatus.hasLibJli) {
            val reason = "No se encontró libjli.so en ${javaHome.absolutePath}. Importa ${runtimeSpec.displayName} para iniciar la JVM real."
            logBus.log(LogLevel.WARN, "JVM", reason)
            return LaunchPreparationResult.NeedsNativeRuntime(config, plan, reason)
        }

        return LaunchPreparationResult.ReadyForJvm(config, plan)
    }

    fun startNativeJvm(config: LaunchConfiguration, onExit: (Int) -> Unit) {
        Thread({
            NativeLauncherBridge.initLogger(
                logPath = config.logFile.absolutePath,
                callback = object : NativeLogCallback {
                    override fun onNativeLog(level: String, message: String) {
                        val lvl = when (level.uppercase()) {
                            "ERROR" -> LogLevel.ERROR
                            "WARN" -> LogLevel.WARN
                            else -> LogLevel.INFO
                        }
                        logBus.log(lvl, "JVM", message)
                    }
                }
            )
            config.envVars.forEach { (k, v) ->
                NativeLauncherBridge.setEnv(k, v)
            }
            val exitCode = NativeLauncherBridge.launchJvm(
                javaHome = config.javaHomeDir.absolutePath,
                gameDir = config.gameDir.absolutePath,
                rendererLib = config.renderer.soFileName,
                args = config.jvmAndGameArgs.toTypedArray()
            )
            logBus.log(
                if (exitCode == 0) LogLevel.INFO else LogLevel.ERROR,
                "JVM",
                "Proceso JVM finalizado con código de salida: $exitCode"
            )
            onExit(exitCode)
        }, "KubeLaunch-JVM-Thread").start()
    }

    private fun buildEnvironmentVariables(
        javaHome: File,
        gameDir: File,
        renderer: RendererBackend,
        audio: AudioBackend,
        nativeDir: File
    ): Map<String, String> {
        val ldPath = listOf(
            "${javaHome.absolutePath}/lib/jli",
            "${javaHome.absolutePath}/lib/server",
            "${javaHome.absolutePath}/lib",
            nativeDir.absolutePath
        ).joinToString(":")

        return buildMap {
            put("HOME", gameDir.absolutePath)
            put("TMPDIR", File(gameDir, "tmp").apply { mkdirs() }.absolutePath)
            put("JAVA_HOME", javaHome.absolutePath)
            put("LD_LIBRARY_PATH", ldPath)
            put("ALSOFT_DRIVERS", audio.envValue)
            put("POJAV_RENDERER", renderer.id)
            putAll(renderer.envVars)
        }
    }

    private fun buildJvmAndGameArguments(
        instance: InstanceEntity,
        account: AccountEntity,
        plan: VersionDownloadPlan,
        settings: LauncherSettings,
        gameDir: File
    ): List<String> {
        val ram = instance.allocatedRamMb.coerceIn(512, 8192)
        val cp = plan.classpathEntries.joinToString(":") { it.absolutePath }
        val customArgs = instance.customJvmArgs
            .split(" ")
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        return buildList {
            add("-Xmx${ram}M")
            add("-Xms512M")
            add("-Duser.home=${gameDir.absolutePath}")
            add("-Dorg.lwjgl.opengl.libname=${RendererBackend.fromId(instance.rendererId).soFileName}")
            add("-Dorg.lwjgl.openal.libname=libopenal.so")
            add("-Dminecraft.launcher.brand=KubeLaunch")
            add("-Dminecraft.launcher.version=1.0.0")
            add("-Dlog4j2.formatMsgNoLookups=true")
            addAll(customArgs)
            add("-cp")
            add(cp)
            add(plan.mainClass)
            addAll(accountProvider.buildLaunchAuthArguments(account, instance.minecraftVersion))
            add("--version")
            add(instance.minecraftVersion)
            add("--gameDir")
            add(gameDir.absolutePath)
            add("--assetsDir")
            add(plan.assetsDir.absolutePath)
            add("--assetIndex")
            add(plan.assetIndexId)
            add("--versionType")
            add("release")
            val scale = instance.resolutionScalePercent.coerceIn(50, 100) / 100f
            add("--width")
            add((1280 * scale).toInt().toString())
            add("--height")
            add((720 * scale).toInt().toString())
        }
    }
}
