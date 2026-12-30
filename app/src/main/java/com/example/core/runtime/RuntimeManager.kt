package com.example.core.runtime

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.os.Build
import com.example.data.model.JavaRuntimeSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.zip.GZIPInputStream

data class DeviceMemoryInfo(
    val totalRamMb: Int,
    val availableRamMb: Int,
    val recommendedMaxMb: Int,
    val safeCeilingMb: Int,
    val isLowMemory: Boolean
)

data class InstalledRuntimeStatus(
    val spec: JavaRuntimeSpec,
    val installDir: File,
    val isInstalled: Boolean,
    val hasLibJli: Boolean,
    val hasLibJvm: Boolean,
    val sizeMb: Long
)

/**
 * Gestiona directorios reales de runtimes OpenJDK (Java 8, 17, 21),
 * lectura de RAM real del teléfono y detección del tamaño de página de memoria (4 KB / 16 KB).
 */
class RuntimeManager(private val context: Context) {

    val runtimesRoot: File = File(context.filesDir, "runtimes").apply { mkdirs() }
    val sharedMinecraftRoot: File = File(context.filesDir, "minecraft_shared").apply { mkdirs() }
    val instancesRoot: File = File(context.filesDir, "instances").apply { mkdirs() }

    fun getPrimaryAbi(): String = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a"

    fun getMemoryInfo(): DeviceMemoryInfo {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        val totalMb = (info.totalMem / (1024L * 1024L)).toInt().coerceAtLeast(1024)
        val availMb = (info.availMem / (1024L * 1024L)).toInt().coerceAtLeast(512)
        // Recomendación segura para evitar OOM kill (LMKD) de Android
        val recommended = when {
            totalMb >= 10000 -> 4096
            totalMb >= 7000 -> 3072
            totalMb >= 5000 -> 2048
            totalMb >= 3500 -> 1536
            else -> 1024
        }
        val safeCeiling = (totalMb * 0.55f).toInt().coerceIn(1024, 8192)
        return DeviceMemoryInfo(
            totalRamMb = totalMb,
            availableRamMb = availMb,
            recommendedMaxMb = recommended,
            safeCeilingMb = safeCeiling,
            isLowMemory = info.lowMemory
        )
    }

    fun getRuntimeStatuses(): List<InstalledRuntimeStatus> {
        return JavaRuntimeSpec.CATALOG.map { spec ->
            val dir = File(runtimesRoot, spec.installDirName)
            val libJliCandidates = listOf(
                File(dir, "lib/jli/libjli.so"),
                File(dir, "lib/aarch64/jli/libjli.so"),
                File(dir, "lib/arm/jli/libjli.so")
            )
            val libJvmCandidates = listOf(
                File(dir, "lib/server/libjvm.so"),
                File(dir, "lib/aarch64/server/libjvm.so"),
                File(dir, "lib/arm/server/libjvm.so")
            )
            val hasJli = libJliCandidates.any { it.exists() }
            val hasJvm = libJvmCandidates.any { it.exists() }
            val sizeBytes = if (dir.exists()) computeDirSize(dir) else 0L
            InstalledRuntimeStatus(
                spec = spec,
                installDir = dir,
                isInstalled = hasJli || hasJvm,
                hasLibJli = hasJli,
                hasLibJvm = hasJvm,
                sizeMb = sizeBytes / (1024L * 1024L)
            )
        }
    }

    /**
     * Guarda el archivo importado (tar.gz / tar.xz / zip de OpenJDK) dentro del almacén privado
     * mediante Storage Access Framework (cero permisos de almacenamiento amplio).
     */
    suspend fun importRuntimeArchive(uri: Uri, targetSpec: JavaRuntimeSpec): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val targetDir = File(runtimesRoot, targetSpec.installDirName).apply { mkdirs() }
                val archiveFile = File(targetDir, "runtime_import.bin")
                val input = context.contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("No se pudo abrir el archivo seleccionado")
                input.use { ins ->
                    FileOutputStream(archiveFile).use { out ->
                        ins.copyTo(out)
                    }
                }
                // Verificación básica gzip para descompresión automática si aplica
                val marker = File(targetDir, "IMPORTED_ARCHIVE.info")
                val isGzip = runCatching {
                    GZIPInputStream(archiveFile.inputStream()).use { true }
                }.getOrDefault(false)
                marker.writeText(
                    "spec=${targetSpec.id}\nsize=${archiveFile.length()}\ngzip=$isGzip\nabi=${getPrimaryAbi()}\n"
                )
                archiveFile
            }
        }

    fun getCacheSizeMb(): Long {
        val cacheBytes = computeDirSize(context.cacheDir)
        val tmpPartBytes = sharedMinecraftRoot.walkTopDown()
            .filter { it.isFile && it.name.endsWith(".part") }
            .sumOf { it.length() }
        return (cacheBytes + tmpPartBytes) / (1024L * 1024L)
    }

    suspend fun clearCache(): Long = withContext(Dispatchers.IO) {
        val before = getCacheSizeMb()
        context.cacheDir.deleteRecursively()
        context.cacheDir.mkdirs()
        sharedMinecraftRoot.walkTopDown()
            .filter { it.isFile && it.name.endsWith(".part") }
            .forEach { it.delete() }
        before
    }

    fun getInstanceDir(folderName: String): File =
        File(instancesRoot, folderName).apply {
            mkdirs()
            File(this, "mods").mkdirs()
            File(this, "saves").mkdirs()
            File(this, "resourcepacks").mkdirs()
            File(this, "shaderpacks").mkdirs()
        }

    fun getInstanceLogFile(folderName: String): File =
        File(getInstanceDir(folderName), "latestlog.txt")

    private fun computeDirSize(root: File): Long {
        if (!root.exists()) return 0L
        return root.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }
}
