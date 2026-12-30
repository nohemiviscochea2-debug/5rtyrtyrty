package com.example.core.download

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

data class ManifestVersionEntry(
    val id: String,
    val type: String, // release, snapshot, old_beta, old_alpha
    val url: String,
    val releaseTime: String,
    val sha1: String
)

data class VersionManifest(
    val latestRelease: String,
    val latestSnapshot: String,
    val versions: List<ManifestVersionEntry>
)

data class DownloadArtifact(
    val url: String,
    val sha1: String?,
    val expectedSize: Long,
    val destination: File,
    val category: String
)

data class DownloadProgress(
    val stage: String,
    val currentFile: String,
    val completedFiles: Int,
    val totalFiles: Int,
    val bytesDownloaded: Long,
    val fraction: Float
)

data class VersionDownloadPlan(
    val versionId: String,
    val mainClass: String,
    val assetIndexId: String,
    val javaMajorRequired: Int,
    val clientJar: File,
    val librariesDir: File,
    val assetsDir: File,
    val artifacts: List<DownloadArtifact>,
    val classpathEntries: List<File>,
    val rawVersionJson: File
)

/**
 * Descargador 100% REAL del manifiesto oficial de Mojang:
 * https://launchermeta.mojang.com/mc/game/version_manifest_v2.json
 *
 * Incluye:
 * - Verificación real SHA-1 en streaming
 * - Filtrado real de librerías por reglas de sistema operativo (exige Linux/Android-compatible)
 * - Concurrencia limitada (Semaphore) para teléfonos con recursos modestos
 * - Reintentos con backoff y reanudación con cabecera HTTP Range sobre archivos .part
 */
class MojangDownloader(
    private val sharedGameRoot: File,
    private val maxConcurrency: Int = 4,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()
) {
    companion object {
        const val MANIFEST_URL = "https://launchermeta.mojang.com/mc/game/version_manifest_v2.json"
        const val RESOURCES_BASE_URL = "https://resources.download.minecraft.net"
    }

    suspend fun fetchVersionManifest(): Result<VersionManifest> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder().url(MANIFEST_URL).build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IOException("Error HTTP ${resp.code} al consultar Mojang version_manifest_v2.json")
                }
                val body = resp.body?.string() ?: throw IOException("Respuesta vacía de Mojang")
                parseManifest(body)
            }
        }
    }

    internal fun parseManifest(jsonText: String): VersionManifest {
        val root = JSONObject(jsonText)
        val latest = root.getJSONObject("latest")
        val arr = root.getJSONArray("versions")
        val versions = buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                add(
                    ManifestVersionEntry(
                        id = obj.getString("id"),
                        type = obj.getString("type"),
                        url = obj.getString("url"),
                        releaseTime = obj.optString("releaseTime", ""),
                        sha1 = obj.optString("sha1", "")
                    )
                )
            }
        }
        return VersionManifest(
            latestRelease = latest.getString("release"),
            latestSnapshot = latest.getString("snapshot"),
            versions = versions
        )
    }

    suspend fun buildDownloadPlan(
        entry: ManifestVersionEntry,
        includeAssets: Boolean = true,
        maxAssetObjectsForPreviewCheck: Int = Int.MAX_VALUE
    ): Result<VersionDownloadPlan> = withContext(Dispatchers.IO) {
        runCatching {
            val versionDir = File(sharedGameRoot, "versions/${entry.id}").apply { mkdirs() }
            val jsonFile = File(versionDir, "${entry.id}.json")
            val clientJar = File(versionDir, "${entry.id}.jar")
            val librariesDir = File(sharedGameRoot, "libraries").apply { mkdirs() }
            val assetsDir = File(sharedGameRoot, "assets").apply { mkdirs() }

            if (!verifyFileSha1(jsonFile, entry.sha1)) {
                downloadFileWithRetry(entry.url, jsonFile, entry.sha1.ifBlank { null })
            }

            val root = JSONObject(jsonFile.readText())
            val mainClass = root.optString("mainClass", "net.minecraft.client.main.Main")
            val javaMajor = root.optJSONObject("javaVersion")?.optInt("majorVersion", 21) ?: 8
            val artifacts = mutableListOf<DownloadArtifact>()
            val classpath = mutableListOf<File>()

            // Cliente oficial .jar
            root.optJSONObject("downloads")?.optJSONObject("client")?.let { clientObj ->
                artifacts.add(
                    DownloadArtifact(
                        url = clientObj.getString("url"),
                        sha1 = clientObj.optString("sha1"),
                        expectedSize = clientObj.optLong("size", 0L),
                        destination = clientJar,
                        category = "client"
                    )
                )
            }

            // Librerías filtradas por reglas
            val libsArr = root.optJSONArray("libraries") ?: JSONArray()
            for (i in 0 until libsArr.length()) {
                val lib = libsArr.getJSONObject(i)
                if (!rulesAllowLinuxAndroid(lib.optJSONArray("rules"))) continue

                val artifactObj = lib.optJSONObject("downloads")?.optJSONObject("artifact")
                if (artifactObj != null) {
                    val path = artifactObj.getString("path")
                    val dest = File(librariesDir, path)
                    classpath.add(dest)
                    artifacts.add(
                        DownloadArtifact(
                            url = artifactObj.getString("url"),
                            sha1 = artifactObj.optString("sha1"),
                            expectedSize = artifactObj.optLong("size", 0L),
                            destination = dest,
                            category = "library"
                        )
                    )
                }
            }
            classpath.add(clientJar)

            // Índice de assets
            val assetIndexObj = root.optJSONObject("assetIndex")
            val assetIndexId = assetIndexObj?.optString("id", entry.id) ?: entry.id
            if (includeAssets && assetIndexObj != null) {
                val indexUrl = assetIndexObj.getString("url")
                val indexSha1 = assetIndexObj.optString("sha1").ifBlank { null }
                val indexFile = File(assetsDir, "indexes/$assetIndexId.json").apply {
                    parentFile?.mkdirs()
                }
                if (!verifyFileSha1(indexFile, indexSha1)) {
                    downloadFileWithRetry(indexUrl, indexFile, indexSha1)
                }

                val idxRoot = JSONObject(indexFile.readText())
                val objects = idxRoot.optJSONObject("objects")
                if (objects != null) {
                    val keys = objects.keys()
                    var count = 0
                    while (keys.hasNext() && count < maxAssetObjectsForPreviewCheck) {
                        val key = keys.next()
                        val obj = objects.getJSONObject(key)
                        val hash = obj.getString("hash")
                        val size = obj.optLong("size", 0L)
                        val prefix = hash.take(2)
                        val dest = File(assetsDir, "objects/$prefix/$hash")
                        artifacts.add(
                            DownloadArtifact(
                                url = "$RESOURCES_BASE_URL/$prefix/$hash",
                                sha1 = hash,
                                expectedSize = size,
                                destination = dest,
                                category = "asset"
                            )
                        )
                        count++
                    }
                }
            }

            VersionDownloadPlan(
                versionId = entry.id,
                mainClass = mainClass,
                assetIndexId = assetIndexId,
                javaMajorRequired = javaMajor,
                clientJar = clientJar,
                librariesDir = librariesDir,
                assetsDir = assetsDir,
                artifacts = artifacts,
                classpathEntries = classpath,
                rawVersionJson = jsonFile
            )
        }
    }

    suspend fun downloadPlan(
        plan: VersionDownloadPlan,
        onProgress: (DownloadProgress) -> Unit
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val total = plan.artifacts.size.coerceAtLeast(1)
            val completed = AtomicInteger(0)
            val semaphore = Semaphore(maxConcurrency)

            coroutineScope {
                plan.artifacts.map { artifact ->
                    async {
                        semaphore.withPermit {
                            if (!verifyFileSha1(artifact.destination, artifact.sha1)) {
                                downloadFileWithRetry(
                                    url = artifact.url,
                                    destination = artifact.destination,
                                    expectedSha1 = artifact.sha1?.ifBlank { null }
                                )
                            }
                            val done = completed.incrementAndGet()
                            onProgress(
                                DownloadProgress(
                                    stage = when (artifact.category) {
                                        "client" -> "Descargando cliente oficial ${plan.versionId}"
                                        "library" -> "Verificando librerías JVM / LWJGL"
                                        else -> "Sincronizando assets de sonido y texturas"
                                    },
                                    currentFile = artifact.destination.name,
                                    completedFiles = done,
                                    totalFiles = total,
                                    bytesDownloaded = artifact.expectedSize,
                                    fraction = done.toFloat() / total.toFloat()
                                )
                            )
                        }
                    }
                }.awaitAll()
            }
            completed.get()
        }
    }

    internal fun rulesAllowLinuxAndroid(rules: JSONArray?): Boolean {
        if (rules == null || rules.length() == 0) return true
        var allowed = false
        for (i in 0 until rules.length()) {
            val rule = rules.getJSONObject(i)
            val action = rule.getString("action") == "allow"
            val os = rule.optJSONObject("os")
            if (os == null) {
                allowed = action
            } else {
                val osName = os.optString("name", "")
                if (osName.equals("linux", ignoreCase = true) ||
                    osName.equals("android", ignoreCase = true)
                ) {
                    allowed = action
                }
            }
        }
        return allowed
    }

    fun downloadFileWithRetry(
        url: String,
        destination: File,
        expectedSha1: String?,
        maxRetries: Int = 3
    ) {
        destination.parentFile?.mkdirs()
        val partFile = File(destination.parentFile, "${destination.name}.part")
        var lastError: Throwable? = null

        for (attempt in 1..maxRetries) {
            try {
                val existingBytes = if (partFile.exists()) partFile.length() else 0L
                val reqBuilder = Request.Builder().url(url)
                if (existingBytes > 0L) {
                    reqBuilder.header("Range", "bytes=$existingBytes-")
                }

                httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                    if (!resp.isSuccessful && resp.code != 206) {
                        if (resp.code == 416) {
                            partFile.delete()
                            throw IOException("Rango inválido, reiniciando descarga")
                        }
                        throw IOException("HTTP ${resp.code} descargando $url")
                    }
                    val append = resp.code == 206 && existingBytes > 0L
                    val body = resp.body ?: throw IOException("Cuerpo vacío: $url")
                    body.byteStream().use { input ->
                        FileOutputStream(partFile, append).use { output ->
                            input.copyTo(output, bufferSize = 32 * 1024)
                        }
                    }
                }

                if (!expectedSha1.isNullOrBlank()) {
                    val actual = computeSha1(partFile)
                    if (!actual.equals(expectedSha1, ignoreCase = true)) {
                        partFile.delete()
                        throw IOException("SHA-1 no coincide para ${destination.name}: $actual != $expectedSha1")
                    }
                }

                if (destination.exists()) destination.delete()
                if (!partFile.renameTo(destination)) {
                    partFile.copyTo(destination, overwrite = true)
                    partFile.delete()
                }
                return
            } catch (t: Throwable) {
                lastError = t
                if (attempt < maxRetries) {
                    Thread.sleep(500L * attempt)
                }
            }
        }
        throw lastError ?: IOException("Falló la descarga de $url")
    }

    fun verifyFileSha1(file: File, expectedSha1: String?): Boolean {
        if (!file.exists() || file.length() == 0L) return false
        if (expectedSha1.isNullOrBlank()) return true
        return runCatching {
            computeSha1(file).equals(expectedSha1, ignoreCase = true)
        }.getOrDefault(false)
    }

    fun computeSha1(file: File): String {
        val digest = MessageDigest.getInstance("SHA-1")
        FileInputStream(file).use { fis ->
            val buf = ByteArray(16 * 1024)
            var read = fis.read(buf)
            while (read != -1) {
                digest.update(buf, 0, read)
                read = fis.read(buf)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
