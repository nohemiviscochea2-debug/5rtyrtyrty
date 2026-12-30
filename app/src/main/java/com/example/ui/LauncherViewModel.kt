package com.example.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.core.download.DownloadProgress
import com.example.core.download.ManifestVersionEntry
import com.example.core.instances.ModpackImporter
import com.example.core.launch.LaunchPreparationResult
import com.example.core.logs.CrashAnalyzer
import com.example.core.logs.CrashDiagnosis
import com.example.core.logs.LogEntry
import com.example.core.logs.LogLevel
import com.example.core.runtime.DeviceMemoryInfo
import com.example.core.runtime.InstalledRuntimeStatus
import com.example.data.local.AccountEntity
import com.example.data.local.InstanceEntity
import com.example.data.model.AudioBackend
import com.example.data.model.DefaultTouchLayout
import com.example.data.model.JavaRuntimeSpec
import com.example.data.model.LauncherSettings
import com.example.data.model.ModLoaderType
import com.example.data.model.OfflineUuidGenerator
import com.example.data.model.RendererBackend
import com.example.data.model.TouchControlButton
import com.example.nativebridge.NativeLauncherBridge
import com.example.nativebridge.NativeLoadStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface LaunchUiState {
    data object Idle : LaunchUiState
    data class Preparing(val progress: DownloadProgress) : LaunchUiState
    data class ReadyToLaunchGameActivity(val instanceName: String, val needsNativeRuntime: Boolean, val reason: String?) : LaunchUiState
    data class Error(val message: String) : LaunchUiState
}

data class ManifestUiState(
    val isLoading: Boolean = false,
    val latestRelease: String = "",
    val latestSnapshot: String = "",
    val versions: List<ManifestVersionEntry> = emptyList(),
    val error: String? = null
)

class LauncherViewModel(
    private val container: AppContainer
) : ViewModel() {

    val accounts: StateFlow<List<AccountEntity>> = container.repository.accounts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val instances: StateFlow<List<InstanceEntity>> = container.repository.instances
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<LauncherSettings> = container.settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LauncherSettings())

    val touchLayout: StateFlow<List<TouchControlButton>> = container.settingsStore.touchLayoutFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DefaultTouchLayout.defaultButtons)

    val logs: StateFlow<List<LogEntry>> = container.logBus.entries

    private val _launchState = MutableStateFlow<LaunchUiState>(LaunchUiState.Idle)
    val launchState: StateFlow<LaunchUiState> = _launchState.asStateFlow()

    private val _manifestState = MutableStateFlow(ManifestUiState())
    val manifestState: StateFlow<ManifestUiState> = _manifestState.asStateFlow()

    private val _memoryInfo = MutableStateFlow(container.runtimeManager.getMemoryInfo())
    val memoryInfo: StateFlow<DeviceMemoryInfo> = _memoryInfo.asStateFlow()

    private val _runtimes = MutableStateFlow(container.runtimeManager.getRuntimeStatuses())
    val runtimes: StateFlow<List<InstalledRuntimeStatus>> = _runtimes.asStateFlow()

    private val _cacheSizeMb = MutableStateFlow(container.runtimeManager.getCacheSizeMb())
    val cacheSizeMb: StateFlow<Long> = _cacheSizeMb.asStateFlow()

    private val _feedbackBanner = MutableStateFlow<String?>(null)
    val feedbackBanner: StateFlow<String?> = _feedbackBanner.asStateFlow()

    val nativeStatus: NativeLoadStatus = NativeLauncherBridge.status
    val primaryAbi: String = container.runtimeManager.getPrimaryAbi()

    init {
        viewModelScope.launch {
            seedDefaultsIfEmpty()
            refreshManifest()
        }
    }

    private suspend fun seedDefaultsIfEmpty() {
        val mem = container.runtimeManager.getMemoryInfo()
        if (container.repository.accountCount() == 0) {
            val defaultAcc = container.accountProvider.createAccount("JugadorLocal")
            val accId = container.repository.insertAccount(defaultAcc)
            container.settingsStore.updateSettings { it.copy(activeAccountId = accId) }
        }
        if (container.repository.instanceCount() == 0) {
            val instId = container.repository.insertInstance(
                InstanceEntity(
                    name = "Supervivencia 1.21.4",
                    minecraftVersion = "1.21.4",
                    loaderType = ModLoaderType.VANILLA.name,
                    loaderVersion = "",
                    rendererId = RendererBackend.HOLY_GL4ES.id,
                    javaRuntimeId = JavaRuntimeSpec.recommendedForVersion("1.21.4").id,
                    allocatedRamMb = mem.recommendedMaxMb,
                    resolutionScalePercent = 75,
                    customJvmArgs = "-XX:+UseG1GC -XX:+UnlockExperimentalVMOptions",
                    folderName = "supervivencia_1_21_4"
                )
            )
            container.repository.insertInstance(
                InstanceEntity(
                    name = "Fabric Optimizado",
                    minecraftVersion = "1.21.1",
                    loaderType = ModLoaderType.FABRIC.name,
                    loaderVersion = "0.16.9",
                    rendererId = RendererBackend.LTW.id,
                    javaRuntimeId = "jre-21",
                    allocatedRamMb = mem.recommendedMaxMb,
                    resolutionScalePercent = 80,
                    customJvmArgs = "-XX:+UseG1GC",
                    folderName = "fabric_1_21_1"
                )
            )
            container.settingsStore.updateSettings { it.copy(activeInstanceId = instId) }
        }
    }

    fun refreshManifest() {
        if (_manifestState.value.isLoading) return
        viewModelScope.launch {
            _manifestState.update { it.copy(isLoading = true, error = null) }
            val result = container.downloader.fetchVersionManifest()
            result.onSuccess { manifest ->
                _manifestState.value = ManifestUiState(
                    isLoading = false,
                    latestRelease = manifest.latestRelease,
                    latestSnapshot = manifest.latestSnapshot,
                    versions = manifest.versions
                )
                container.logBus.log(
                    LogLevel.INFO,
                    "Mojang",
                    "Manifiesto actualizado: ${manifest.versions.size} versiones (última estable: ${manifest.latestRelease})"
                )
            }.onFailure { err ->
                _manifestState.update {
                    it.copy(isLoading = false, error = err.message ?: "Sin conexión con Mojang")
                }
            }
        }
    }

    fun selectActiveAccount(id: Long) {
        viewModelScope.launch {
            container.settingsStore.updateSettings { it.copy(activeAccountId = id) }
        }
    }

    fun selectActiveInstance(id: Long) {
        viewModelScope.launch {
            container.settingsStore.updateSettings { it.copy(activeInstanceId = id) }
        }
    }

    fun createLocalAccount(username: String, avatarUri: String?): String? {
        val error = container.accountProvider.validateUsername(username)
        if (error != null) return error
        val entity = container.accountProvider.createAccount(username, avatarUri)
        viewModelScope.launch {
            val id = container.repository.insertAccount(entity)
            container.settingsStore.updateSettings { it.copy(activeAccountId = id) }
            _feedbackBanner.value = "Cuenta local '${entity.username}' creada (UUID v3)"
        }
        return null
    }

    fun updateLocalAccount(account: AccountEntity, newUsername: String, newAvatarUri: String?): String? {
        val error = container.accountProvider.validateUsername(newUsername)
        if (error != null) return error
        val clean = newUsername.trim()
        val updated = account.copy(
            username = clean,
            uuidOffline = OfflineUuidGenerator.generate(clean),
            avatarUri = newAvatarUri
        )
        viewModelScope.launch {
            container.repository.updateAccount(updated)
            _feedbackBanner.value = "Cuenta '${clean}' actualizada"
        }
        return null
    }

    fun duplicateAccount(account: AccountEntity) {
        val base = account.username.take(12)
        val candidate = "${base}_2"
        val finalName = if (OfflineUuidGenerator.isValidUsername(candidate)) candidate else "Jugador_${(10..99).random()}"
        viewModelScope.launch {
            val copy = container.accountProvider.createAccount(finalName, account.avatarUri)
            container.repository.insertAccount(copy)
            _feedbackBanner.value = "Cuenta duplicada como '$finalName'"
        }
    }

    fun deleteAccount(account: AccountEntity) {
        viewModelScope.launch {
            container.repository.deleteAccount(account)
            _feedbackBanner.value = "Cuenta '${account.username}' eliminada"
        }
    }

    fun createInstance(
        name: String,
        mcVersion: String,
        loader: ModLoaderType,
        loaderVersion: String,
        renderer: RendererBackend,
        ramMb: Int,
        resolutionScale: Int,
        customJvmArgs: String
    ) {
        val cleanName = name.trim().ifEmpty { "Minecraft $mcVersion" }
        val folder = cleanName.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_') +
            "_" + (System.currentTimeMillis() % 10000)
        val javaSpec = JavaRuntimeSpec.recommendedForVersion(mcVersion)
        viewModelScope.launch {
            container.runtimeManager.getInstanceDir(folder)
            val id = container.repository.insertInstance(
                InstanceEntity(
                    name = cleanName,
                    minecraftVersion = mcVersion.trim(),
                    loaderType = loader.name,
                    loaderVersion = loaderVersion.trim(),
                    rendererId = renderer.id,
                    javaRuntimeId = javaSpec.id,
                    allocatedRamMb = ramMb,
                    resolutionScalePercent = resolutionScale,
                    customJvmArgs = customJvmArgs.trim(),
                    folderName = folder
                )
            )
            container.settingsStore.updateSettings { it.copy(activeInstanceId = id) }
            _feedbackBanner.value = "Instancia '$cleanName' creada (Java ${javaSpec.majorVersion})"
        }
    }

    fun updateInstance(instance: InstanceEntity) {
        viewModelScope.launch {
            container.repository.updateInstance(instance)
            _feedbackBanner.value = "Instancia '${instance.name}' guardada"
        }
    }

    fun deleteInstance(instance: InstanceEntity) {
        viewModelScope.launch {
            container.repository.deleteInstance(instance)
            container.runtimeManager.getInstanceDir(instance.folderName).deleteRecursively()
            _feedbackBanner.value = "Instancia '${instance.name}' eliminada"
        }
    }

    fun importModpack(context: Context, uri: Uri) {
        viewModelScope.launch {
            val stagingFolder = "modpack_${System.currentTimeMillis() % 100000}"
            val stagingDir = container.runtimeManager.getInstanceDir(stagingFolder)
            val result = ModpackImporter.inspectAndStage(context, uri, stagingDir)
            result.onSuccess { info ->
                val javaSpec = JavaRuntimeSpec.recommendedForVersion(info.minecraftVersion)
                val id = container.repository.insertInstance(
                    InstanceEntity(
                        name = info.suggestedName,
                        minecraftVersion = info.minecraftVersion,
                        loaderType = info.loaderType,
                        loaderVersion = info.loaderVersion,
                        rendererId = settings.value.globalRendererId,
                        javaRuntimeId = javaSpec.id,
                        allocatedRamMb = _memoryInfo.value.recommendedMaxMb,
                        resolutionScalePercent = settings.value.resolutionScalePercent,
                        folderName = stagingFolder
                    )
                )
                container.settingsStore.updateSettings { it.copy(activeInstanceId = id) }
                _feedbackBanner.value = "Modpack '${info.suggestedName}' importado (${info.minecraftVersion}, ${info.modCountHint} archivos)"
            }.onFailure { err ->
                stagingDir.deleteRecursively()
                _feedbackBanner.value = "Error importando modpack: ${err.message}"
            }
        }
    }

    fun importRuntimeArchive(uri: Uri, spec: JavaRuntimeSpec) {
        viewModelScope.launch {
            val result = container.runtimeManager.importRuntimeArchive(uri, spec)
            result.onSuccess {
                _runtimes.value = container.runtimeManager.getRuntimeStatuses()
                _feedbackBanner.value = "Archivo de ${spec.displayName} guardado en el almacén privado"
            }.onFailure { err ->
                _feedbackBanner.value = "Error importando runtime: ${err.message}"
            }
        }
    }

    fun updateGlobalRenderer(renderer: RendererBackend) {
        viewModelScope.launch {
            container.settingsStore.updateSettings { it.copy(globalRendererId = renderer.id) }
        }
    }

    fun updateResolutionScale(percent: Int) {
        viewModelScope.launch {
            container.settingsStore.updateSettings { it.copy(resolutionScalePercent = percent.coerceIn(50, 100)) }
        }
    }

    fun updateMaxFps(fps: Int) {
        viewModelScope.launch {
            container.settingsStore.updateSettings { it.copy(maxFps = fps.coerceIn(20, 240)) }
        }
    }

    fun updateAllocatedRam(ramMb: Int) {
        viewModelScope.launch {
            container.settingsStore.updateSettings { it.copy(allocatedRamMb = ramMb) }
        }
    }

    fun updateAudioBackend(backend: AudioBackend) {
        viewModelScope.launch {
            container.settingsStore.updateSettings { it.copy(audioBackendId = backend.id) }
        }
    }

    fun updateMouseSensitivity(value: Float) {
        viewModelScope.launch {
            container.settingsStore.updateSettings { it.copy(mouseSensitivity = value) }
        }
    }

    fun updateControlsOpacity(value: Float) {
        viewModelScope.launch {
            container.settingsStore.updateSettings { it.copy(controlsOpacity = value) }
        }
    }

    fun update16KbCheck(enabled: Boolean) {
        viewModelScope.launch {
            container.settingsStore.updateSettings { it.copy(prefer16KbCheck = enabled) }
        }
    }

    fun saveTouchLayout(buttons: List<TouchControlButton>) {
        viewModelScope.launch {
            container.settingsStore.saveTouchLayout(buttons)
            _feedbackBanner.value = "Layout táctil guardado en JSON"
        }
    }

    fun clearCache() {
        viewModelScope.launch {
            val freed = container.runtimeManager.clearCache()
            _cacheSizeMb.value = container.runtimeManager.getCacheSizeMb()
            _feedbackBanner.value = "Caché limpiada ($freed MB liberados)"
        }
    }

    fun refreshDiagnostics() {
        _memoryInfo.value = container.runtimeManager.getMemoryInfo()
        _runtimes.value = container.runtimeManager.getRuntimeStatuses()
        _cacheSizeMb.value = container.runtimeManager.getCacheSizeMb()
    }

    fun clearFeedbackBanner() {
        _feedbackBanner.value = null
    }

    fun clearLaunchState() {
        _launchState.value = LaunchUiState.Idle
    }

    fun launchSelected(instance: InstanceEntity, account: AccountEntity) {
        viewModelScope.launch {
            container.repository.markInstancePlayed(instance.id)
            _launchState.value = LaunchUiState.Preparing(
                DownloadProgress("Iniciando verificación real…", instance.minecraftVersion, 0, 1, 0L, 0.02f)
            )
            when (
                val result = container.launchCoordinator.prepareLaunch(
                    instance = instance,
                    account = account,
                    settings = settings.value,
                    downloadAssets = true
                ) { progress ->
                    _launchState.value = LaunchUiState.Preparing(progress)
                }
            ) {
                is LaunchPreparationResult.ReadyForJvm -> {
                    _launchState.value = LaunchUiState.ReadyToLaunchGameActivity(
                        instanceName = instance.name,
                        needsNativeRuntime = false,
                        reason = null
                    )
                }
                is LaunchPreparationResult.NeedsNativeRuntime -> {
                    _launchState.value = LaunchUiState.ReadyToLaunchGameActivity(
                        instanceName = instance.name,
                        needsNativeRuntime = true,
                        reason = result.reason
                    )
                }
                is LaunchPreparationResult.Failed -> {
                    _launchState.value = LaunchUiState.Error(result.errorMessage)
                }
            }
        }
    }

    fun analyzeCurrentLogs(): CrashDiagnosis? = CrashAnalyzer.analyze(logs.value)
    fun exportLogs(): String = container.logBus.exportText()
    fun getInstanceFolderPath(instance: InstanceEntity): String =
        container.runtimeManager.getInstanceDir(instance.folderName).absolutePath

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return LauncherViewModel(container) as T
        }
    }
}
