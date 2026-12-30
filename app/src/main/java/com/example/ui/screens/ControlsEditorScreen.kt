package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import com.example.R
import com.example.data.model.DefaultTouchLayout
import com.example.data.model.TouchControlButton
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.OnEmerald
import com.example.ui.theme.TextSecondary
import kotlin.math.roundToInt

@Composable
fun ControlsEditorScreen(
    initialButtons: List<TouchControlButton>,
    initialOpacity: Float,
    onOpacityChange: (Float) -> Unit,
    onSaveLayout: (List<TouchControlButton>) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    var buttons by remember(initialButtons) { mutableStateOf(initialButtons) }
    var opacity by remember(initialOpacity) { mutableFloatStateOf(initialOpacity) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        // Barra superior del editor
        Surface(
            color = ObsidianSurface,
            border = BorderStroke(1.dp, ObsidianBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("controls_editor_back")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.action_back))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Editor táctil (GLFW)", style = MaterialTheme.typography.titleMedium)
                    Text("Arrastra cada botón para reposicionarlo", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                }
                IconButton(
                    onClick = { buttons = DefaultTouchLayout.defaultButtons },
                    modifier = Modifier.testTag("controls_reset_button")
                ) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = "Restablecer")
                }
                Spacer(Modifier.width(4.dp))
                Button(
                    onClick = {
                        onOpacityChange(opacity)
                        onSaveLayout(buttons)
                        onBack()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = OnEmerald),
                    modifier = Modifier.testTag("controls_save_button")
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.action_save))
                }
            }
        }

        // Control de opacidad global en vivo
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Opacidad ${(opacity * 100).toInt()}%",
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.width(100.dp)
            )
            Slider(
                value = opacity,
                onValueChange = { opacity = it },
                valueRange = 0.2f..1.0f,
                modifier = Modifier.weight(1f)
            )
        }

        // Lienzo interactivo drag-and-drop
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp)
                .clip(MaterialTheme.shapes.large)
                .background(Color(0xFF0A0D12))
                .border(1.dp, ObsidianBorder, MaterialTheme.shapes.large)
        ) {
            val density = LocalDensity.current
            val areaWidthPx = with(density) { maxWidth.toPx() }
            val areaHeightPx = with(density) { maxHeight.toPx() }

            buttons.forEach { btn ->
                val btnPx = with(density) { btn.sizeDp.dp.toPx() }
                val offsetX = (btn.xFraction * (areaWidthPx - btnPx)).coerceIn(0f, (areaWidthPx - btnPx).coerceAtLeast(0f))
                val offsetY = (btn.yFraction * (areaHeightPx - btnPx)).coerceIn(0f, (areaHeightPx - btnPx).coerceAtLeast(0f))

                Box(
                    modifier = Modifier
                        .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                        .size(btn.sizeDp.dp)
                        .alpha(opacity)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF1E293B).copy(alpha = 0.85f))
                        .border(1.5.dp, EmeraldPrimary.copy(alpha = 0.8f), RoundedCornerShape(12.dp))
                        .pointerInput(btn.id, areaWidthPx, areaHeightPx) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                val maxW = (areaWidthPx - btnPx).coerceAtLeast(1f)
                                val maxH = (areaHeightPx - btnPx).coerceAtLeast(1f)
                                buttons = buttons.map { item ->
                                    if (item.id == btn.id) {
                                        val nextX = ((item.xFraction * maxW) + dragAmount.x).coerceIn(0f, maxW) / maxW
                                        val nextY = ((item.yFraction * maxH) + dragAmount.y).coerceIn(0f, maxH) / maxH
                                        item.copy(xFraction = nextX, yFraction = nextY)
                                    } else item
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = btn.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White
                    )
                }
            }
        }
    }
}
