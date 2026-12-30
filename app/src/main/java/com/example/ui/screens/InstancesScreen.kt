package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.runtime.DeviceMemoryInfo
import com.example.data.local.InstanceEntity
import com.example.data.model.JavaRuntimeSpec
import com.example.data.model.ModLoaderType
import com.example.data.model.RendererBackend
import com.example.ui.ManifestUiState
import com.example.ui.components.KubeCard
import com.example.ui.components.LoaderBadge
import com.example.ui.components.StatusBadge
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanSecondary
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.OnEmerald
import com.example.ui.theme.TextSecondary

@Composable
fun InstancesScreen(
    instances: List<InstanceEntity>,
    activeInstanceId: Long,
    manifestState: ManifestUiState,
    memoryInfo: DeviceMemoryInfo,
    getFolderPath: (InstanceEntity) -> String,
    onSelectInstance: (Long) -> Unit,
    onCreateInstance: (String, String, ModLoaderType, String, RendererBackend, Int, Int, String) -> Unit,
    onUpdateInstance: (InstanceEntity) -> Unit,
    onDeleteInstance: (InstanceEntity) -> Unit,
    onImportModpack: (Uri) -> Unit,
    onRefreshManifest: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingInstance by remember { mutableStateOf<InstanceEntity?>(null) }

    val modpackPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportModpack(uri)
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.nav_instances),
                            style = MaterialTheme.typography.headlineLarge
                        )
                        Text(
                            text = "${instances.size} entornos aislados (.minecraft)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            modpackPicker.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("import_modpack_button"),
                        border = BorderStroke(1.dp, ObsidianBorder)
                    ) {
                        Icon(Icons.Rounded.Archive, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(".mrpack / .zip")
                    }
                }
            }

            if (instances.isEmpty()) {
                item {
                    val previewPainter = if (LocalInspectionMode.current) {
                        painterResource(R.drawable.img_empty_instances)
                    } else null
                    KubeCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AsyncImage(
                                model = R.drawable.img_empty_instances,
                                contentDescription = stringResource(R.string.desc_empty_instances),
                                placeholder = previewPainter,
                                error = previewPainter,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth(0.7f)
                                    .aspectRatio(4f / 3f)
                                    .clip(MaterialTheme.shapes.medium)
                            )
                            Text(
                                text = stringResource(R.string.empty_instances_title),
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = stringResource(R.string.empty_instances_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                    }
                }
            } else {
                items(instances, key = { it.id }) { inst ->
                    val isActive = inst.id == activeInstanceId
                    val renderer = RendererBackend.fromId(inst.rendererId)
                    val javaSpec = JavaRuntimeSpec.byId(inst.javaRuntimeId)
                    KubeCard(
                        modifier = Modifier.fillMaxWidth(),
                        borderColor = if (isActive) EmeraldPrimary.copy(alpha = 0.65f) else ObsidianBorder
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = inst.name,
                                            style = MaterialTheme.typography.titleLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (isActive) {
                                            StatusBadge(
                                                label = stringResource(R.string.active_badge),
                                                accent = EmeraldPrimary,
                                                container = EmeraldContainer
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        LoaderBadge(inst.loaderType)
                                        StatusBadge(
                                            label = inst.minecraftVersion,
                                            accent = CyanSecondary,
                                            container = CyanContainer
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { onSelectInstance(inst.id) },
                                    modifier = Modifier.testTag("select_instance_${inst.id}")
                                ) {
                                    Icon(
                                        Icons.Rounded.PlayArrow,
                                        contentDescription = "Seleccionar instancia",
                                        tint = if (isActive) EmeraldPrimary else TextSecondary
                                    )
                                }
                                IconButton(
                                    onClick = { editingInstance = inst },
                                    modifier = Modifier.testTag("edit_instance_${inst.id}")
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.action_edit), modifier = Modifier.size(20.dp))
                                }
                                IconButton(
                                    onClick = { onDeleteInstance(inst) },
                                    modifier = Modifier.testTag("delete_instance_${inst.id}")
                                ) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = stringResource(R.string.action_delete),
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            Text(
                                text = "${renderer.shortName} · Java ${javaSpec.majorVersion} · ${inst.allocatedRamMb} MB · ${inst.resolutionScalePercent}% res",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary
                            )

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.FolderOpen,
                                    contentDescription = null,
                                    tint = TextSecondary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = getFolderPath(inst),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showCreateDialog = true },
            containerColor = EmeraldPrimary,
            contentColor = OnEmerald,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("create_instance_fab")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Nueva instancia")
        }
    }

    if (showCreateDialog) {
        InstanceFormDialog(
            title = "Nueva instancia",
            initial = null,
            manifestState = manifestState,
            memoryInfo = memoryInfo,
            onRefreshManifest = onRefreshManifest,
            onDismiss = { showCreateDialog = false },
            onConfirm = { name, ver, loader, loaderVer, renderer, ram, res, jvmArgs ->
                onCreateInstance(name, ver, loader, loaderVer, renderer, ram, res, jvmArgs)
                showCreateDialog = false
            }
        )
    }

    editingInstance?.let { inst ->
        InstanceFormDialog(
            title = "Configurar instancia",
            initial = inst,
            manifestState = manifestState,
            memoryInfo = memoryInfo,
            onRefreshManifest = onRefreshManifest,
            onDismiss = { editingInstance = null },
            onConfirm = { name, ver, loader, loaderVer, renderer, ram, res, jvmArgs ->
                val javaSpec = JavaRuntimeSpec.recommendedForVersion(ver)
                onUpdateInstance(
                    inst.copy(
                        name = name.ifBlank { inst.name },
                        minecraftVersion = ver,
                        loaderType = loader.name,
                        loaderVersion = loaderVer,
                        rendererId = renderer.id,
                        javaRuntimeId = javaSpec.id,
                        allocatedRamMb = ram,
                        resolutionScalePercent = res,
                        customJvmArgs = jvmArgs
                    )
                )
                editingInstance = null
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InstanceFormDialog(
    title: String,
    initial: InstanceEntity?,
    manifestState: ManifestUiState,
    memoryInfo: DeviceMemoryInfo,
    onRefreshManifest: () -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (String, String, ModLoaderType, String, RendererBackend, Int, Int, String) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var version by remember {
        mutableStateOf(initial?.minecraftVersion ?: manifestState.latestRelease.ifBlank { "1.21.4" })
    }
    var loader by remember {
        mutableStateOf(
            initial?.let { runCatching { ModLoaderType.valueOf(it.loaderType) }.getOrNull() }
                ?: ModLoaderType.VANILLA
        )
    }
    var loaderVersion by remember { mutableStateOf(initial?.loaderVersion ?: "") }
    var renderer by remember {
        mutableStateOf(RendererBackend.fromId(initial?.rendererId ?: RendererBackend.HOLY_GL4ES.id))
    }
    var ramMb by remember {
        mutableFloatStateOf((initial?.allocatedRamMb ?: memoryInfo.recommendedMaxMb).toFloat())
    }
    var resolution by remember {
        mutableFloatStateOf((initial?.resolutionScalePercent ?: 75).toFloat())
    }
    var jvmArgs by remember { mutableStateOf(initial?.customJvmArgs ?: "-XX:+UseG1GC") }
    var versionDropdownOpen by remember { mutableStateOf(false) }

    val availableVersions = remember(manifestState.versions, version) {
        val base = manifestState.versions.filter { it.type == "release" || it.id.startsWith("26.") }.take(25)
        if (version.isBlank()) base else base.filter { it.id.contains(version, ignoreCase = true) }.ifEmpty { base }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        title = { Text(title, style = MaterialTheme.typography.headlineMedium) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nombre de la instancia") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("instance_name_input")
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    ExposedDropdownMenuBox(
                        expanded = versionDropdownOpen,
                        onExpandedChange = { versionDropdownOpen = it },
                        modifier = Modifier.weight(1f)
                    ) {
                        OutlinedTextField(
                            value = version,
                            onValueChange = { version = it },
                            label = { Text("Versión Minecraft") },
                            singleLine = true,
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = versionDropdownOpen) },
                            modifier = Modifier
                                .menuAnchor(MenuAnchorType.PrimaryEditable)
                                .fillMaxWidth()
                        )
                        if (availableVersions.isNotEmpty()) {
                            ExposedDropdownMenu(
                                expanded = versionDropdownOpen,
                                onDismissRequest = { versionDropdownOpen = false },
                                containerColor = ObsidianSurfaceHigh
                            ) {
                                availableVersions.forEach { entry ->
                                    DropdownMenuItem(
                                        text = { Text("${entry.id} (${entry.type})") },
                                        onClick = {
                                            version = entry.id
                                            versionDropdownOpen = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                    IconButton(onClick = onRefreshManifest) {
                        Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.action_refresh))
                    }
                }

                Text("Cargador de mods", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    ModLoaderType.entries.take(3).forEach { type ->
                        FilterChip(
                            selected = loader == type,
                            onClick = { loader = type },
                            label = { Text(type.displayName) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    ModLoaderType.entries.drop(3).forEach { type ->
                        FilterChip(
                            selected = loader == type,
                            onClick = { loader = type },
                            label = { Text(type.displayName) }
                        )
                    }
                }

                if (loader != ModLoaderType.VANILLA) {
                    OutlinedTextField(
                        value = loaderVersion,
                        onValueChange = { loaderVersion = it },
                        label = { Text("Versión de ${loader.displayName}") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Text("Renderizador", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf(RendererBackend.HOLY_GL4ES, RendererBackend.LTW, RendererBackend.ZINK).forEach { r ->
                        FilterChip(
                            selected = renderer == r,
                            onClick = { renderer = r },
                            label = { Text(r.shortName) }
                        )
                    }
                }

                Text(
                    "RAM asignada: ${ramMb.toInt()} MB (recomendada: ${memoryInfo.recommendedMaxMb} MB)",
                    style = MaterialTheme.typography.labelMedium
                )
                Slider(
                    value = ramMb,
                    onValueChange = { ramMb = (it / 256f).toInt() * 256f },
                    valueRange = 512f..memoryInfo.safeCeilingMb.coerceAtLeast(2048).toFloat()
                )

                Text(
                    "Escala de resolución: ${resolution.toInt()}%",
                    style = MaterialTheme.typography.labelMedium
                )
                Slider(
                    value = resolution,
                    onValueChange = { resolution = (it / 5f).toInt() * 5f },
                    valueRange = 50f..100f
                )

                OutlinedTextField(
                    value = jvmArgs,
                    onValueChange = { jvmArgs = it },
                    label = { Text("Argumentos JVM adicionales") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(name, version.ifBlank { "1.21.4" }, loader, loaderVersion, renderer, ramMb.toInt(), resolution.toInt(), jvmArgs)
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = OnEmerald),
                modifier = Modifier.testTag("save_instance_button")
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}
