package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.runtime.DeviceMemoryInfo
import com.example.core.runtime.InstalledRuntimeStatus
import com.example.data.model.AudioBackend
import com.example.data.model.JavaRuntimeSpec
import com.example.data.model.LauncherSettings
import com.example.data.model.RendererBackend
import com.example.nativebridge.NativeLoadStatus
import com.example.ui.components.KubeCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanSecondary
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.TextSecondary

@Composable
fun SettingsScreen(
    settings: LauncherSettings,
    memoryInfo: DeviceMemoryInfo,
    runtimes: List<InstalledRuntimeStatus>,
    cacheSizeMb: Long,
    nativeStatus: NativeLoadStatus,
    primaryAbi: String,
    onSelectRenderer: (RendererBackend) -> Unit,
    onResolutionScaleChange: (Int) -> Unit,
    onMaxFpsChange: (Int) -> Unit,
    onRamChange: (Int) -> Unit,
    onSelectAudio: (AudioBackend) -> Unit,
    onMouseSensitivityChange: (Float) -> Unit,
    onControlsOpacityChange: (Float) -> Unit,
    on16KbCheckChange: (Boolean) -> Unit,
    onImportRuntime: (Uri, JavaRuntimeSpec) -> Unit,
    onOpenControlsEditor: () -> Unit,
    onClearCache: () -> Unit,
    modifier: Modifier = Modifier
) {
    var pendingRuntimeSpec by remember { mutableStateOf<JavaRuntimeSpec?>(null) }
    val runtimePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val spec = pendingRuntimeSpec
        if (uri != null && spec != null) {
            onImportRuntime(uri, spec)
        }
        pendingRuntimeSpec = null
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column {
                    Text(
                        text = stringResource(R.string.nav_settings),
                        style = MaterialTheme.typography.headlineLarge
                    )
                    Text(
                        text = "Renderizadores, OpenJDK, memoria y controles",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }

            // GRÁFICOS / RENDERIZADOR
            item {
                SectionHeader("Gráficos y renderizador", Icons.Rounded.Speed)
                Spacer(Modifier.height(8.dp))
                KubeCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        RendererBackend.entries.forEach { renderer ->
                            val selected = settings.globalRendererId == renderer.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectRenderer(renderer) }
                                    .padding(vertical = 6.dp)
                                    .testTag("renderer_option_${renderer.id}"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (selected) Icons.Rounded.RadioButtonChecked else Icons.Rounded.RadioButtonUnchecked,
                                    contentDescription = null,
                                    tint = if (selected) EmeraldPrimary else TextSecondary
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(renderer.displayName, style = MaterialTheme.typography.titleMedium)
                                    Text(renderer.description, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                                }
                            }
                        }

                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Escala de resolución: ${settings.resolutionScalePercent}%",
                            style = MaterialTheme.typography.labelMedium
                        )
                        Slider(
                            value = settings.resolutionScalePercent.toFloat(),
                            onValueChange = { onResolutionScaleChange((it / 5f).toInt() * 5) },
                            valueRange = 50f..100f
                        )

                        Text(
                            "Límite máximo de FPS: ${settings.maxFps}",
                            style = MaterialTheme.typography.labelMedium
                        )
                        Slider(
                            value = settings.maxFps.toFloat(),
                            onValueChange = { onMaxFpsChange((it / 10f).toInt() * 10) },
                            valueRange = 20f..140f
                        )
                    }
                }
            }

            // JAVA Y MEMORIA
            item {
                SectionHeader("Java y memoria", Icons.Rounded.Memory)
                Spacer(Modifier.height(8.dp))
                KubeCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "RAM física: ${memoryInfo.totalRamMb} MB · Libre ahora: ${memoryInfo.availableRamMb} MB",
                            style = MaterialTheme.typography.labelMedium,
                            color = CyanSecondary
                        )
                        Text(
                            text = "Asignación JVM: ${settings.allocatedRamMb} MB (recomendado: ${memoryInfo.recommendedMaxMb} MB para evitar OOM)",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Slider(
                            value = settings.allocatedRamMb.toFloat().coerceIn(512f, memoryInfo.safeCeilingMb.coerceAtLeast(2048).toFloat()),
                            onValueChange = { onRamChange((it / 256f).toInt() * 256) },
                            valueRange = 512f..memoryInfo.safeCeilingMb.coerceAtLeast(2048).toFloat(),
                            modifier = Modifier.testTag("ram_slider")
                        )

                        Spacer(Modifier.height(4.dp))
                        runtimes.forEach { st ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(st.spec.displayName, style = MaterialTheme.typography.titleMedium)
                                        StatusBadge(
                                            label = if (st.hasLibJli) "LISTO" else "PENDIENTE",
                                            accent = if (st.hasLibJli) EmeraldPrimary else AmberWarn,
                                            container = if (st.hasLibJli) EmeraldContainer else AmberContainer
                                        )
                                    }
                                    Text(st.spec.recommendedFor, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                                }
                                OutlinedButton(
                                    onClick = {
                                        pendingRuntimeSpec = st.spec
                                        runtimePicker.launch(arrayOf("*/*"))
                                    },
                                    modifier = Modifier.height(48.dp),
                                    border = BorderStroke(1.dp, ObsidianBorder)
                                ) {
                                    Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Importar")
                                }
                            }
                        }
                    }
                }
            }

            // AUDIO Y CONTROLES
            item {
                SectionHeader("Audio y controles", Icons.Rounded.GraphicEq)
                Spacer(Modifier.height(8.dp))
                KubeCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Backend OpenAL Soft", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AudioBackend.entries.forEach { backend ->
                                FilterChip(
                                    selected = settings.audioBackendId == backend.id,
                                    onClick = { onSelectAudio(backend) },
                                    label = { Text(backend.displayName) }
                                )
                            }
                        }

                        Text(
                            "Sensibilidad del ratón: ${"%.2f".format(settings.mouseSensitivity)}x",
                            style = MaterialTheme.typography.labelMedium
                        )
                        Slider(
                            value = settings.mouseSensitivity,
                            onValueChange = onMouseSensitivityChange,
                            valueRange = 0.25f..2.5f
                        )

                        Text(
                            "Transparencia global de botones: ${(settings.controlsOpacity * 100).toInt()}%",
                            style = MaterialTheme.typography.labelMedium
                        )
                        Slider(
                            value = settings.controlsOpacity,
                            onValueChange = onControlsOpacityChange,
                            valueRange = 0.2f..1.0f
                        )

                        OutlinedButton(
                            onClick = onOpenControlsEditor,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("settings_controls_editor_button"),
                            border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.5f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = EmeraldPrimary)
                        ) {
                            Icon(Icons.Rounded.TouchApp, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Abrir editor visual drag-and-drop")
                        }
                    }
                }
            }

            // SISTEMA Y DIAGNÓSTICO
            item {
                SectionHeader("Sistema y diagnóstico", Icons.Rounded.Tune)
                Spacer(Modifier.height(8.dp))
                KubeCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Verificar alineación 16 KB (Android 15+)", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "ABI activa: $primaryAbi · Requerido por -Wl,-z,max-page-size=16384",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary
                                )
                            }
                            Switch(
                                checked = settings.prefer16KbCheck,
                                onCheckedChange = on16KbCheckChange
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Terminal, contentDescription = null, tint = CyanSecondary, modifier = Modifier.size(18.dp))
                            Text(
                                text = when (nativeStatus) {
                                    is NativeLoadStatus.Loaded -> "libkubelaunch.so cargada (${nativeStatus.eglInfo})"
                                    is NativeLoadStatus.Unavailable -> "libkubelaunch.so ausente en este APK"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (nativeStatus is NativeLoadStatus.Loaded) EmeraldPrimary else AmberWarn
                            )
                        }

                        OutlinedButton(
                            onClick = onClearCache,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("clear_cache_button"),
                            border = BorderStroke(1.dp, ObsidianBorder),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)
                        ) {
                            Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Limpiar caché temporal ($cacheSizeMb MB)")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(title, style = MaterialTheme.typography.titleLarge)
    }
}
