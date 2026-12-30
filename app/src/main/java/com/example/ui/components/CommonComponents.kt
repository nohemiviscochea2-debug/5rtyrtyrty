package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.logs.CrashDiagnosis
import com.example.core.logs.LogEntry
import com.example.core.logs.LogLevel
import com.example.data.model.ModLoaderType
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanSecondary
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.TextSecondary

@Composable
fun KubeCard(
    modifier: Modifier = Modifier,
    containerColor: Color = ObsidianSurface,
    borderColor: Color = ObsidianBorder,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 1.dp,
        content = content
    )
}

@Composable
fun StatusBadge(
    label: String,
    accent: Color,
    container: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(container)
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun LoaderBadge(loaderName: String, modifier: Modifier = Modifier) {
    val type = runCatching { ModLoaderType.valueOf(loaderName) }.getOrDefault(ModLoaderType.VANILLA)
    val (accent, bg) = when (type) {
        ModLoaderType.VANILLA -> EmeraldPrimary to EmeraldContainer
        ModLoaderType.FABRIC -> CyanSecondary to CyanContainer
        ModLoaderType.FORGE, ModLoaderType.NEOFORGE -> AmberWarn to AmberContainer
        ModLoaderType.OPTIFINE -> EmeraldPrimary to EmeraldContainer
    }
    StatusBadge(label = type.displayName.uppercase(), accent = accent, container = bg, modifier = modifier)
}

@Composable
fun AccountAvatar(
    avatarUri: String?,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_avatar_default)
    } else {
        null
    }
    val model: Any = if (!avatarUri.isNullOrBlank()) avatarUri else R.drawable.img_avatar_default

    AsyncImage(
        model = model,
        contentDescription = stringResource(R.string.desc_account_avatar),
        placeholder = previewPainter,
        error = painterResource(R.drawable.img_avatar_default),
        contentScale = ContentScale.Crop,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .border(1.5.dp, EmeraldPrimary.copy(alpha = 0.65f), CircleShape)
            .background(ObsidianSurfaceHigh)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveConsoleSheet(
    logs: List<LogEntry>,
    diagnosis: CrashDiagnosis?,
    onDismiss: () -> Unit,
    onExportText: () -> String
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val clipboard = LocalClipboardManager.current
    var filterLevel by remember { mutableStateOf<LogLevel?>(null) }

    val filtered = remember(logs, filterLevel) {
        if (filterLevel == null) logs else logs.filter { it.level == filterLevel }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ObsidianSurface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Terminal,
                    contentDescription = null,
                    tint = EmeraldPrimary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Consola en vivo · latestlog.txt",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "${logs.size} líneas registradas",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
                IconButton(
                    onClick = { clipboard.setText(AnnotatedString(onExportText())) },
                    modifier = Modifier.testTag("copy_logs_button")
                ) {
                    Icon(
                        Icons.Rounded.ContentCopy,
                        contentDescription = stringResource(R.string.action_copy_logs),
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_close),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // Filtros INFO / WARN / ERROR
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = filterLevel == null,
                    onClick = { filterLevel = null },
                    label = { Text("TODO") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = EmeraldContainer,
                        selectedLabelColor = EmeraldPrimary
                    )
                )
                FilterChip(
                    selected = filterLevel == LogLevel.INFO,
                    onClick = { filterLevel = LogLevel.INFO },
                    label = { Text("INFO") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CyanContainer,
                        selectedLabelColor = CyanSecondary
                    )
                )
                FilterChip(
                    selected = filterLevel == LogLevel.WARN,
                    onClick = { filterLevel = LogLevel.WARN },
                    label = { Text("WARN") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = AmberContainer,
                        selectedLabelColor = AmberWarn
                    )
                )
                FilterChip(
                    selected = filterLevel == LogLevel.ERROR,
                    onClick = { filterLevel = LogLevel.ERROR },
                    label = { Text("ERROR") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CrimsonContainer,
                        selectedLabelColor = CrimsonError
                    )
                )
            }

            diagnosis?.let { diag ->
                Spacer(Modifier.height(10.dp))
                DiagnosisCard(diag)
            }

            Spacer(Modifier.height(10.dp))

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 240.dp, max = 380.dp),
                shape = MaterialTheme.shapes.medium,
                color = Color(0xFF07090D),
                border = BorderStroke(1.dp, ObsidianBorder)
            ) {
                if (filtered.isEmpty()) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(24.dp)) {
                        Text(
                            text = "Sin registros todavía. Pulsa JUGAR para consultar el manifiesto real y registrar la preparación.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(filtered, key = { it.id }) { entry ->
                            val color = when (entry.level) {
                                LogLevel.INFO -> Color(0xFFCBD5E1)
                                LogLevel.WARN -> AmberWarn
                                LogLevel.ERROR -> CrimsonError
                            }
                            Text(
                                text = "[${entry.timestamp}] [${entry.level.name}] [${entry.tag}] ${entry.message}",
                                style = MaterialTheme.typography.labelSmall,
                                color = color
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DiagnosisCard(diagnosis: CrashDiagnosis, modifier: Modifier = Modifier) {
    val isWarn = diagnosis.severity == LogLevel.WARN
    val accent = if (isWarn) AmberWarn else CrimsonError
    val bg = if (isWarn) AmberContainer.copy(alpha = 0.7f) else CrimsonContainer.copy(alpha = 0.7f)
    val icon = if (isWarn) Icons.Rounded.WarningAmber else Icons.Rounded.ErrorOutline

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = bg,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Diagnóstico: ${diagnosis.title}",
                    style = MaterialTheme.typography.titleMedium,
                    color = accent
                )
            }
            Text(
                text = diagnosis.summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            diagnosis.recommendations.forEach { rec ->
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier
                            .padding(top = 3.dp)
                            .size(13.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = rec,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f)
                    )
                }
            }
        }
    }
}
