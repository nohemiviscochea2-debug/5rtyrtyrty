package com.example.core.instances

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream

data class ImportedModpackInfo(
    val suggestedName: String,
    val minecraftVersion: String,
    val loaderType: String,
    val loaderVersion: String,
    val modCountHint: Int
)

/**
 * Inspector real de modpacks locales en formato Modrinth (.mrpack) y CurseForge (.zip).
 * Extrae metadatos desde modrinth.index.json o manifest.json usando SAF sin permisos amplios.
 */
object ModpackImporter {

    suspend fun inspectAndStage(
        context: Context,
        uri: Uri,
        stagingDir: File
    ): Result<ImportedModpackInfo> = withContext(Dispatchers.IO) {
        runCatching {
            stagingDir.mkdirs()
            val input = context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("No se pudo leer el archivo .mrpack / .zip")

            var modrinthJson: String? = null
            var curseManifestJson: String? = null
            var zipEntriesCount = 0

            ZipInputStream(input).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val safeName = entry.name.replace("\\", "/")
                    // Prevención de Zip Slip
                    if (!safeName.contains("..")) {
                        when {
                            safeName.equals("modrinth.index.json", ignoreCase = true) -> {
                                modrinthJson = zis.bufferedReader().readText()
                            }
                            safeName.equals("manifest.json", ignoreCase = true) -> {
                                curseManifestJson = zis.bufferedReader().readText()
                            }
                            safeName.endsWith(".jar", ignoreCase = true) -> {
                                zipEntriesCount++
                            }
                        }
                        if (safeName.startsWith("overrides/") && !entry.isDirectory) {
                            val rel = safeName.removePrefix("overrides/")
                            val outFile = File(stagingDir, rel)
                            if (outFile.canonicalPath.startsWith(stagingDir.canonicalPath)) {
                                outFile.parentFile?.mkdirs()
                                FileOutputStream(outFile).use { zis.copyTo(it) }
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            if (modrinthJson != null) {
                val root = JSONObject(modrinthJson!!)
                val deps = root.optJSONObject("dependencies") ?: JSONObject()
                val mcVersion = deps.optString("minecraft", "1.21.4")
                val (loader, lVer) = when {
                    deps.has("neoforge") -> "NEOFORGE" to deps.optString("neoforge")
                    deps.has("fabric-loader") -> "FABRIC" to deps.optString("fabric-loader")
                    deps.has("forge") -> "FORGE" to deps.optString("forge")
                    else -> "VANILLA" to ""
                }
                val fileCount = root.optJSONArray("files")?.length() ?: zipEntriesCount
                ImportedModpackInfo(
                    suggestedName = root.optString("name", "Modpack Modrinth"),
                    minecraftVersion = mcVersion,
                    loaderType = loader,
                    loaderVersion = lVer,
                    modCountHint = fileCount
                )
            } else if (curseManifestJson != null) {
                val root = JSONObject(curseManifestJson!!)
                val mc = root.optJSONObject("minecraft") ?: JSONObject()
                val mcVersion = mc.optString("version", "1.20.1")
                val loaders = mc.optJSONArray("modLoaders")
                val primaryLoader = if (loaders != null && loaders.length() > 0) {
                    loaders.getJSONObject(0).optString("id", "vanilla")
                } else "vanilla"
                val (loader, lVer) = when {
                    primaryLoader.startsWith("neoforge-") -> "NEOFORGE" to primaryLoader.removePrefix("neoforge-")
                    primaryLoader.startsWith("fabric-") -> "FABRIC" to primaryLoader.removePrefix("fabric-")
                    primaryLoader.startsWith("forge-") -> "FORGE" to primaryLoader.removePrefix("forge-")
                    else -> "VANILLA" to ""
                }
                val filesCount = root.optJSONArray("files")?.length() ?: zipEntriesCount
                ImportedModpackInfo(
                    suggestedName = root.optString("name", "Modpack CurseForge"),
                    minecraftVersion = mcVersion,
                    loaderType = loader,
                    loaderVersion = lVer,
                    modCountHint = filesCount
                )
            } else {
                ImportedModpackInfo(
                    suggestedName = "Pack Importado",
                    minecraftVersion = "1.21.4",
                    loaderType = "VANILLA",
                    loaderVersion = "",
                    modCountHint = zipEntriesCount
                )
            }
        }
    }
}
