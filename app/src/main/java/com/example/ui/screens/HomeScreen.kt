package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.runtime.DeviceMemoryInfo
import com.example.data.local.AccountEntity
import com.example.data.local.InstanceEntity
import com.example.data.model.JavaRuntimeSpec
import com.example.data.model.LauncherSettings
import com.example.data.model.RendererBackend
import com.example.nativebridge.NativeLoadStatus
import com.example.ui.LaunchUiState
import com.example.ui.ManifestUiState
import com.example.ui.components.AccountAvatar
import com.example.ui.components.KubeCard
import com.example.ui.components.LoaderBadge
import com.example.ui.components.StatusBadge
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanSecondary
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.OnEmerald
import com.example.ui.theme.TextSecondary

@Composable
fun HomeScreen(
    instances: List<InstanceEntity>,
    accounts: List<AccountEntity>,
    settings: LauncherSettings,
    manifestState: ManifestUiState,
    launchState: LaunchUiState,
    memoryInfo: DeviceMemoryInfo,
    nativeStatus: NativeLoadStatus,
    primaryAbi: String,
    onSelectInstance: (Long) -> Unit,
    onSelectAccount: (Long) -> Unit,
    onPlayClick: (InstanceEntity, AccountEntity) -> Unit,
    onOpenConsole: () -> Unit,
    onOpenControlsEditor: () -> Unit,
    onNavigateAccounts: () -> Unit,
    onNavigateInstances: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeInstance = instances.firstOrNull { it.id == settings.activeInstanceId } ?: instances.firstOrNull()
    val activeAccount = accounts.firstOrNull { it.id == settings.activeAccountId } ?: accounts.firstOrNull()
    val isPreparing = launchState is LaunchUiState.Preparing

    var showInstanceMenu by remember { mutableStateOf(false) }
    var showAccountMenu by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Cabecera compacta + cuenta local activa
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "OpenJDK · GLFW · EGL / Vulkan",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldPrimary
                        )
                    }

                    Box {
                        Surface(
                            modifier = Modifier
                                .testTag("home_account_selector")
                                .clickable {
                                    if (accounts.isEmpty()) onNavigateAccounts()
                                    else showAccountMenu = true
                                },
                            shape = RoundedCornerShape(999.dp),
                            color = ObsidianSurface,
                            border = BorderStroke(1.dp, ObsidianBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 6.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AccountAvatar(avatarUri = activeAccount?.avatarUri, size = 32.dp)
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = activeAccount?.username ?: "Sin cuenta",
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = stringResource(R.string.offline_badge),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = EmeraldPrimary
                                    )
                                }
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    Icons.Rounded.ArrowDropDown,
                                    contentDescription = "Cambiar cuenta",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = showAccountMenu,
                            onDismissRequest = { showAccountMenu = false },
                            containerColor = ObsidianSurfaceHigh
                        ) {
                            accounts.forEach { acc ->
                                DropdownMenuItem(
                                    text = { Text(acc.username) },
                                    leadingIcon = {
                                        AccountAvatar(avatarUri = acc.avatarUri, size = 24.dp)
                                    },
                                    onClick = {
                                        onSelectAccount(acc.id)
                                        showAccountMenu = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Hero banner atmosférico voxel
            item {
                val previewPainter = if (LocalInspectionMode.current) {
                    painterResource(R.drawable.img_hero_banner)
                } else null

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 8.8f)
                        .clip(MaterialTheme.shapes.extraLarge)
                ) {
                    AsyncImage(
                        model = R.drawable.img_hero_banner,
                        contentDescription = stringResource(R.string.desc_hero_banner),
                        placeholder = previewPainter,
                        error = previewPainter,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        ObsidianBg.copy(alpha = 0.92f),
                                        ObsidianBg.copy(alpha = 0.55f),
                                        Color.Transparent
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (activeInstance != null) {
                                LoaderBadge(activeInstance.loaderType)
                            }
                            StatusBadge(
                                label = primaryAbi.uppercase(),
                                accent = CyanSecondary,
                                container = CyanContainer
                            )
                        }

                        Column {
                            Text(
                                text = activeInstance?.name ?: "Crea tu primera instancia",
                                style = MaterialTheme.typography.headlineLarge,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(4.dp))
                            val versionInfo = if (manifestState.latestRelease.isNotBlank()) {
                                "Java Edition ${activeInstance?.minecraftVersion ?: "—"} · Última estable: ${manifestState.latestRelease}"
                            } else {
                                "Java Edition ${activeInstance?.minecraftVersion ?: "—"}"
                            }
                            Text(
                                text = versionInfo,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.82f)
                            )
                        }
                    }
                }
            }

            // Selector rápido de instancia + botón JUGAR + progreso real
            item {
                KubeCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("home_instance_selector")
                                    .clickable {
                                        if (instances.isEmpty()) onNavigateInstances()
                                        else showInstanceMenu = true
                                    },
                                shape = MaterialTheme.shapes.medium,
                                color = ObsidianSurfaceHigh,
                                border = BorderStroke(1.dp, ObsidianBorder)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "INSTANCIA ACTIVA",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary
                                        )
                                        Text(
                                            text = activeInstance?.name ?: "Ninguna instancia creada",
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (activeInstance != null) {
                                        Text(
                                            text = activeInstance.minecraftVersion,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = EmeraldPrimary
                                        )
                                    }
                                    Spacer(Modifier.width(4.dp))
                                    Icon(
                                        Icons.Rounded.ArrowDropDown,
                                        contentDescription = "Elegir instancia",
                                        tint = TextSecondary
                                    )
                                }
                            }

                            DropdownMenu(
                                expanded = showInstanceMenu,
                                onDismissRequest = { showInstanceMenu = false },
                                containerColor = ObsidianSurfaceHigh
                            ) {
                                instances.forEach { inst ->
                                    DropdownMenuItem(
                                        text = {
                                            Text("${inst.name} (${inst.minecraftVersion})")
                                        },
                                        onClick = {
                                            onSelectInstance(inst.id)
                                            showInstanceMenu = false
                                        }
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = {
                                if (activeInstance != null && activeAccount != null) {
                                    onPlayClick(activeInstance, activeAccount)
                                }
                            },
                            enabled = !isPreparing && activeInstance != null && activeAccount != null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .testTag("play_button"),
                            shape = MaterialTheme.shapes.medium,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldPrimary,
                                contentColor = OnEmerald,
                                disabledContainerColor = EmeraldContainer,
                                disabledContentColor = EmeraldPrimary
                            )
                        ) {
                            Icon(
                                Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(26.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (isPreparing) stringResource(R.string.action_launching) else stringResource(R.string.action_play),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        // Barra de progreso real de descarga SHA-1
                        AnimatedVisibility(visible = launchState is LaunchUiState.Preparing) {
                            if (launchState is LaunchUiState.Preparing) {
                                val p = launchState.progress
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = p.stage,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = EmeraldPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "${p.completedFiles}/${p.totalFiles}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = TextSecondary
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { p.fraction.coerceIn(0f, 1f) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(8.dp)
                                            .clip(RoundedCornerShape(999.dp)),
                                        color = EmeraldPrimary,
                                        trackColor = ObsidianSurfaceHigh,
                                        strokeCap = StrokeCap.Round
                                    )
                                    Text(
                                        text = p.currentFile,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        AnimatedVisibility(visible = launchState is LaunchUiState.Error) {
                            if (launchState is LaunchUiState.Error) {
                                StatusBadge(
                                    label = launchState.message,
                                    accent = MaterialTheme.colorScheme.error,
                                    container = MaterialTheme.colorScheme.errorContainer,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }

            // Resumen de configuración (Renderizador / Java / RAM)
            item {
                val renderer = RendererBackend.fromId(
                    activeInstance?.rendererId ?: settings.globalRendererId
                )
                val runtime = JavaRuntimeSpec.byId(
                    activeInstance?.javaRuntimeId ?: "jre-21"
                )
                val ram = activeInstance?.allocatedRamMb ?: settings.allocatedRamMb

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TelemetryTile(
                        title = "RENDER",
                        value = renderer.shortName,
                        sub = "${activeInstance?.resolutionScalePercent ?: settings.resolutionScalePercent}% res",
                        icon = Icons.Rounded.Speed,
                        accent = CyanSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    TelemetryTile(
                        title = "RUNTIME",
                        value = "Java ${runtime.majorVersion}",
                        sub = "OpenJDK",
                        icon = Icons.Rounded.Terminal,
                        accent = EmeraldPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    TelemetryTile(
                        title = "MEMORIA",
                        value = "${ram} MB",
                        sub = "de ${memoryInfo.totalRamMb} MB",
                        icon = Icons.Rounded.Memory,
                        accent = AmberWarn,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Estado real del puente nativo JNI / OpenJDK
            item {
                val isLoaded = nativeStatus is NativeLoadStatus.Loaded
                KubeCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = if (isLoaded) EmeraldPrimary.copy(alpha = 0.45f) else AmberWarn.copy(alpha = 0.4f)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isLoaded) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = if (isLoaded) EmeraldPrimary else AmberWarn,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isLoaded) "Puente nativo JNI activo" else "Modo preparación real (sin NDK en este APK)",
                                style = MaterialTheme.typography.titleMedium,
                                color = if (isLoaded) EmeraldPrimary else AmberWarn
                            )
                            Text(
                                text = when (nativeStatus) {
                                    is NativeLoadStatus.Loaded ->
                                        "Página ${nativeStatus.pageSizeBytes / 1024} KB · ${nativeStatus.eglInfo}"
                                    is NativeLoadStatus.Unavailable ->
                                        "Descarga oficial SHA-1 y cuentas offline 100% activas. Compila libkubelaunch.so con -PenableNativeBuild=true para arrancar libjli.so."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }

            // Accesos rápidos: Consola en vivo & Editor táctil
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenConsole,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("home_console_button"),
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, ObsidianBorder)
                    ) {
                        Icon(Icons.Rounded.Terminal, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_open_console))
                    }
                    OutlinedButton(
                        onClick = onOpenControlsEditor,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("home_controls_editor_button"),
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, ObsidianBorder)
                    ) {
                        Icon(Icons.Rounded.TouchApp, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_controls_editor))
                    }
                }
            }
        }
    }
}

@Composable
private fun TelemetryTile(
    title: String,
    value: String,
    sub: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    modifier: Modifier = Modifier
) {
    KubeCard(modifier = modifier) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text(text = title, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = sub,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 1
            )
        }
    }
}
