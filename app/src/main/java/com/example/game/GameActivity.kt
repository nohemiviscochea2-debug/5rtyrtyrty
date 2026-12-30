package com.example.game

import android.os.Bundle
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.KubeLaunchApp
import com.example.R
import com.example.core.logs.CrashAnalyzer
import com.example.core.logs.LogLevel
import com.example.data.model.DefaultTouchLayout
import com.example.nativebridge.NativeLauncherBridge
import com.example.ui.components.DiagnosisCard
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.KubeLaunchTheme
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.OnEmerald
import com.example.ui.theme.TextSecondary
import kotlin.math.roundToInt

/**
 * Actividad nativa a pantalla completa (equivalente a MainActivity/GameSurface de MojoLauncher).
 * - Crea una SurfaceView real de Android y la entrega a ANativeWindow vía JNI.
 * - No renderiza ningún juego falso: si el runtime OpenJDK/NDK falta, muestra el diagnóstico real
 *   y los logs en vivo de latestlog.txt.
 */
class GameActivity : ComponentActivity() {

    companion object {
        const val EXTRA_INSTANCE_NAME = "extra_instance_name"
        const val EXTRA_NEEDS_NATIVE_RUNTIME = "extra_needs_native_runtime"
        const val EXTRA_REASON = "extra_reason"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val container = (application as KubeLaunchApp).container
        val instanceName = intent.getStringExtra(EXTRA_INSTANCE_NAME) ?: "KubeLaunch"
        val needsRuntime = intent.getBooleanExtra(EXTRA_NEEDS_NATIVE_RUNTIME, true)
        val reason = intent.getStringExtra(EXTRA_REASON)

        if (!needsRuntime) {
            container.launchCoordinator.activeLaunchConfig?.let { cfg ->
                container.launchCoordinator.startNativeJvm(cfg) { exitCode ->
                    runOnUiThread {
                        if (exitCode == 0) finish()
                    }
                }
            }
        }

        setContent {
            KubeLaunchTheme {
                val buttons by container.settingsStore.touchLayoutFlow.collectAsState(
                    initial = DefaultTouchLayout.defaultButtons
                )
                val settings by container.settingsStore.settingsFlow.collectAsState(
                    initial = com.example.data.model.LauncherSettings()
                )
                val logs by container.logBus.entries.collectAsState()
                val diagnosis = remember(logs) { CrashAnalyzer.analyze(logs) }

                GameSurfaceScreen(
                    instanceName = instanceName,
                    needsNativeRuntime = needsRuntime,
                    missingReason = reason,
                    buttons = buttons,
                    opacity = settings.controlsOpacity,
                    sensitivity = settings.mouseSensitivity,
                    logs = logs,
                    diagnosis = diagnosis,
                    onExit = { finish() }
                )
            }
        }
    }

    override fun onDestroy() {
        NativeLauncherBridge.setSurface(null, 0, 0)
        super.onDestroy()
    }
}

@Composable
private fun GameSurfaceScreen(
    instanceName: String,
    needsNativeRuntime: Boolean,
    missingReason: String?,
    buttons: List<com.example.data.model.TouchControlButton>,
    opacity: Float,
    sensitivity: Float,
    logs: List<com.example.core.logs.LogEntry>,
    diagnosis: com.example.core.logs.CrashDiagnosis?,
    onExit: () -> Unit
) {
    var showConsole by remember { mutableStateOf(needsNativeRuntime) }
    var filterLevel by remember { mutableStateOf<LogLevel?>(null) }

    val filteredLogs = remember(logs, filterLevel) {
        if (filterLevel == null) logs else logs.filter { it.level == filterLevel }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        // Superficie nativa REAL (SurfaceView -> ANativeWindow -> EGL/GLFW)
        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(sensitivity) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        NativeLauncherBridge.sendCursorDelta(
                            dx = dragAmount.x.toDouble() * sensitivity,
                            dy = dragAmount.y.toDouble() * sensitivity
                        )
                    }
                },
            factory = { ctx ->
                SurfaceView(ctx).apply {
                    contentDescription = ctx.getString(R.string.game_surface_cd)
                    holder.addCallback(object : SurfaceHolder.Callback {
                        override fun surfaceCreated(holder: SurfaceHolder) {
                            NativeLauncherBridge.setSurface(holder.surface, width, height)
                        }

                        override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                            NativeLauncherBridge.setSurface(holder.surface, width, height)
                        }

                        override fun surfaceDestroyed(holder: SurfaceHolder) {
                            NativeLauncherBridge.setSurface(null, 0, 0)
                        }
                    })
                }
            }
        )

        // Capa de controles táctiles GLFW reales (solo si no está cubriendo la consola completa)
        if (!showConsole) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val density = LocalDensity.current
                val wPx = with(density) { maxWidth.toPx() }
                val hPx = with(density) { maxHeight.toPx() }

                buttons.forEach { btn ->
                    val bPx = with(density) { btn.sizeDp.dp.toPx() }
                    val x = (btn.xFraction * (wPx - bPx)).coerceIn(0f, (wPx - bPx).coerceAtLeast(0f))
                    val y = (btn.yFraction * (hPx - bPx)).coerceIn(0f, (hPx - bPx).coerceAtLeast(0f))

                    Box(
                        modifier = Modifier
                            .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
                            .size(btn.sizeDp.dp)
                            .alpha(opacity)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF0F172A).copy(alpha = 0.65f))
                            .pointerInput(btn.id) {
                                detectTapGestures(
                                    onPress = {
                                        if (btn.isMouseButton) {
                                            NativeLauncherBridge.sendMouseButton(btn.glfwKey, 1)
                                        } else {
                                            NativeLauncherBridge.sendKey(btn.glfwKey, 1)
                                        }
                                        tryAwaitRelease()
                                        if (btn.isMouseButton) {
                                            NativeLauncherBridge.sendMouseButton(btn.glfwKey, 0)
                                        } else {
                                            NativeLauncherBridge.sendKey(btn.glfwKey, 0)
                                        }
                                    }
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(btn.label, style = MaterialTheme.typography.labelLarge, color = Color.White)
                    }
                }
            }
        }

        // Botón flotante para abrir/cerrar consola en vivo
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = ObsidianSurface.copy(alpha = 0.9f),
                border = BorderStroke(1.dp, ObsidianBorder)
            ) {
                IconButton(
                    onClick = { showConsole = !showConsole },
                    modifier = Modifier.testTag("game_console_toggle")
                ) {
                    Icon(Icons.Rounded.Terminal, contentDescription = stringResource(R.string.action_open_console), tint = EmeraldPrimary)
                }
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = ObsidianSurface.copy(alpha = 0.9f),
                border = BorderStroke(1.dp, ObsidianBorder)
            ) {
                IconButton(onClick = onExit, modifier = Modifier.testTag("game_exit_button")) {
                    Icon(Icons.Rounded.Close, contentDescription = "Salir", tint = Color.White)
                }
            }
        }

        // Panel real de consola y diagnóstico cuando el usuario lo abre o falta OpenJDK/NDK
        AnimatedVisibility(
            visible = showConsole,
            modifier = Modifier.align(Alignment.Center).fillMaxSize().padding(16.dp)
        ) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = ObsidianBg.copy(alpha = 0.95f),
                border = BorderStroke(1.dp, ObsidianBorder),
                modifier = Modifier.fillMaxSize()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "$instanceName · latestlog.txt",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = if (needsNativeRuntime) {
                                    missingReason ?: stringResource(R.string.runtime_missing_title)
                                } else {
                                    "Superficie ANativeWindow conectada a JVM"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (needsNativeRuntime) AmberWarn else EmeraldPrimary
                            )
                        }
                        Button(
                            onClick = onExit,
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = OnEmerald)
                        ) {
                            Text("Volver al lanzador")
                        }
                    }

                    diagnosis?.let { DiagnosisCard(it) }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = filterLevel == null, onClick = { filterLevel = null }, label = { Text("TODO") })
                        FilterChip(selected = filterLevel == LogLevel.INFO, onClick = { filterLevel = LogLevel.INFO }, label = { Text("INFO") })
                        FilterChip(selected = filterLevel == LogLevel.WARN, onClick = { filterLevel = LogLevel.WARN }, label = { Text("WARN") })
                        FilterChip(selected = filterLevel == LogLevel.ERROR, onClick = { filterLevel = LogLevel.ERROR }, label = { Text("ERROR") })
                    }

                    Surface(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        shape = MaterialTheme.shapes.medium,
                        color = Color(0xFF06080B),
                        border = BorderStroke(1.dp, ObsidianBorder)
                    ) {
                        LazyColumn(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            items(filteredLogs, key = { it.id }) { entry ->
                                val c = when (entry.level) {
                                    LogLevel.INFO -> Color(0xFFCBD5E1)
                                    LogLevel.WARN -> AmberWarn
                                    LogLevel.ERROR -> CrimsonError
                                }
                                Text(
                                    text = "[${entry.timestamp}] [${entry.level.name}] [${entry.tag}] ${entry.message}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
