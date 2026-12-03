
package com.cypherusuh.iidxtouch

import android.os.SystemClock
import android.view.MotionEvent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import java.util.Locale

enum class BackendConnectionStatus {
    CONNECTING,
    CONNECTED,
    FAILED
}

private const val TELEMETRY_TIMEOUT_MS = 120L

private enum class ScratchColorSetting(val label: String) {
    DISK_BACKGROUND("Disk background"),
    LINES("Lines"),
    BACKGROUND("Background")
}

@Composable
fun ScratchScreen(
    connectionStatus: BackendConnectionStatus,
    backendIp: String,
    diskBackgroundColor: Color,
    linesColor: Color,
    backgroundColor: Color,
    localPlatterRotation: Float,
    angularVelocity: Float,
    averageRadius: Float,
    touchAngle: Float,
    fingerCount: Int,
    lastTelemetryAt: Long,
    onReconnect: (String) -> Unit,
    onDiskBackgroundColorChanged: (Color) -> Unit,
    onLinesColorChanged: (Color) -> Unit,
    onBackgroundColorChanged: (Color) -> Unit,
    onTouchEvent: (MotionEvent) -> Unit,
    onTouchAreaSizeChanged: (IntSize) -> Unit,
    onTelemetryTimeout: () -> Unit
) {
    var platterRotation by remember { mutableFloatStateOf(0f) }
    var settingsOpen by remember { mutableStateOf(false) }
    var editableBackendIp by remember(backendIp) { mutableStateOf(backendIp) }
    var colorPickerTarget by remember { mutableStateOf<ScratchColorSetting?>(null) }

    val currentVelocity by rememberUpdatedState(angularVelocity)
    val currentTelemetryAt by rememberUpdatedState(lastTelemetryAt)
    val currentConnectionStatus by rememberUpdatedState(connectionStatus)
    val currentLocalPlatterRotation by rememberUpdatedState(localPlatterRotation)
    val currentOnTelemetryTimeout by rememberUpdatedState(onTelemetryTimeout)

    LaunchedEffect(Unit) {
        var previousFrame = 0L
        var telemetryTimedOut = false

        while (true) {
            withFrameNanos { frameTime ->
                if (previousFrame != 0L) {
                    val deltaSeconds =
                        (frameTime - previousFrame) / 1_000_000_000f

                    val telemetryFresh =
                        SystemClock.uptimeMillis() - currentTelemetryAt <=
                                TELEMETRY_TIMEOUT_MS

                    if (currentConnectionStatus != BackendConnectionStatus.CONNECTED) {
                        platterRotation = currentLocalPlatterRotation
                    } else if (telemetryFresh) {
                        telemetryTimedOut = false

                        platterRotation = (
                                platterRotation +
                                        currentVelocity *
                                        deltaSeconds *
                                        (180f / PI.toFloat())
                                ) % 360f
                    } else if (!telemetryTimedOut) {
                        telemetryTimedOut = true
                        currentOnTelemetryTimeout()
                    }
                }

                previousFrame = frameTime
            }
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundColor)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged(onTouchAreaSizeChanged)
                .pointerInteropFilter { event ->
                    onTouchEvent(event)
                    true
                }
        ) {
            Platter(
                rotation = platterRotation,
                touchAngle = touchAngle,
                touchRadius = averageRadius,
                diskBackgroundColor = diskBackgroundColor,
                linesColor = linesColor,
                modifier = Modifier.fillMaxSize()
            )
        }

        ConnectionAndVelocityPanel(
            connectionStatus = connectionStatus,
            angularVelocity = angularVelocity,
            onOpenSettings = { settingsOpen = true },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 20.dp)
        )

        DiagnosticPanel(
            averageRadius = averageRadius,
            touchAngle = touchAngle,
            fingerCount = fingerCount,
            platterRotation = platterRotation,
            modifier = Modifier.align(Alignment.BottomCenter)
        )

        if (settingsOpen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x99000000))
                    .clickable { settingsOpen = false }
            )

            Column(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight()
                    .width(maxWidth * 0.5f)
                    .background(Color(0xFF303030))
                    .padding(start = 24.dp, end = 16.dp, top = 48.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Button(
                    onClick = { onReconnect(editableBackendIp) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text("Reconnect", color = Color.White)
                }

                OutlinedTextField(
                    value = editableBackendIp,
                    onValueChange = { editableBackendIp = it },
                    label = { Text("Backend IP") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedLabelColor = Color.White,
                        unfocusedLabelColor = Color.White,
                        cursorColor = Color.White,
                        focusedBorderColor = Color.LightGray,
                        unfocusedBorderColor = Color.DarkGray
                    )
                )

                ColorSettingRow(
                    label = "Disk background",
                    color = diskBackgroundColor,
                    onPick = {
                        colorPickerTarget =
                            ScratchColorSetting.DISK_BACKGROUND
                    },
                    onDefault = {
                        onDiskBackgroundColorChanged(
                            ScratchAppearanceDefaults.diskBackground
                        )
                    }
                )

                ColorSettingRow(
                    label = "Lines",
                    color = linesColor,
                    onPick = { colorPickerTarget = ScratchColorSetting.LINES },
                    onDefault = {
                        onLinesColorChanged(ScratchAppearanceDefaults.lines)
                    }
                )

                ColorSettingRow(
                    label = "Background",
                    color = backgroundColor,
                    onPick = {
                        colorPickerTarget = ScratchColorSetting.BACKGROUND
                    },
                    onDefault = {
                        onBackgroundColorChanged(
                            ScratchAppearanceDefaults.background
                        )
                    }
                )
            }
        }
    }

    colorPickerTarget?.let { target ->
        val selectedColor = when (target) {
            ScratchColorSetting.DISK_BACKGROUND -> diskBackgroundColor
            ScratchColorSetting.LINES -> linesColor
            ScratchColorSetting.BACKGROUND -> backgroundColor
        }

        ColorPickerDialog(
            title = target.label,
            initialColor = selectedColor,
            onDismiss = { colorPickerTarget = null },
            onApply = { color ->
                when (target) {
                    ScratchColorSetting.DISK_BACKGROUND ->
                        onDiskBackgroundColorChanged(color)
                    ScratchColorSetting.LINES -> onLinesColorChanged(color)
                    ScratchColorSetting.BACKGROUND ->
                        onBackgroundColorChanged(color)
                }
                colorPickerTarget = null
            }
        )
    }
}

@Composable
private fun ColorSettingRow(
    label: String,
    color: Color,
    onPick: () -> Unit,
    onDefault: () -> Unit
) {
    Column {
        Text(label, color = Color.White)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(color, CircleShape)
                    .border(BorderStroke(2.dp, Color.White), CircleShape)
                    .clickable(onClick = onPick)
            )
            TextButton(onClick = onDefault) {
                Text("Default", color = Color.White)
            }
        }
    }
}

@Composable
private fun ColorPickerDialog(
    title: String,
    initialColor: Color,
    onDismiss: () -> Unit,
    onApply: (Color) -> Unit
) {
    var hexValue by remember(initialColor) {
        mutableStateOf(formatColorHex(initialColor))
    }
    val selectedColor = parseColorHex(hexValue)

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.widthIn(max = 360.dp),
            shape = androidx.compose.material3.MaterialTheme.shapes.large,
            color = Color(0xFF303030)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(title, color = Color.White, fontSize = 20.sp)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .background(selectedColor ?: initialColor, CircleShape)
                            .border(BorderStroke(2.dp, Color.White), CircleShape)
                    )
                    OutlinedTextField(
                        value = hexValue,
                        onValueChange = { hexValue = it },
                        label = { Text("Hex color") },
                        isError = selectedColor == null,
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedLabelColor = Color.White,
                            unfocusedLabelColor = Color.White,
                            cursorColor = Color.White,
                            focusedBorderColor = Color.LightGray,
                            unfocusedBorderColor = Color.DarkGray,
                            errorTextColor = Color.White,
                            errorLabelColor = Color(0xFFFF8A80),
                            errorBorderColor = Color(0xFFFF8A80)
                        )
                    )
                }

                COLOR_PALETTE.chunked(6).forEach { paletteRow ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        paletteRow.forEach { color ->
                            val isSelected =
                                selectedColor?.toArgb() == color.toArgb()
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .background(color, CircleShape)
                                    .border(
                                        BorderStroke(
                                            if (isSelected) 2.dp else 1.dp,
                                            if (isSelected) Color.White
                                            else Color.LightGray
                                        ),
                                        CircleShape
                                    )
                                    .clickable {
                                        hexValue = formatColorHex(color)
                                    }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = Color.White)
                    }
                    Button(
                        onClick = {
                            selectedColor?.let(onApply)
                        },
                        enabled = selectedColor != null
                    ) {
                        Text("Apply", color = Color.White)
                    }
                }
            }
        }
    }
}

private val COLOR_PALETTE = listOf(
    Color(0xFF000000),
    Color(0xFF292929),
    Color(0xFF555555),
    Color(0xFFAAAAAA),
    Color(0xFFFFFFFF),
    Color(0xFF808080),
    Color(0xFFF44336),
    Color(0xFFFF9800),
    Color(0xFFFFEB3B),
    Color(0xFF4CAF50),
    Color(0xFF00BCD4),
    Color(0xFF2196F3),
    Color(0xFF3F51B5),
    Color(0xFF9C27B0),
    Color(0xFFE91E63),
    Color(0xFF795548),
    Color(0xFF009688),
    Color(0xFFCDDC39)
)

private fun formatColorHex(color: Color): String =
    String.format(Locale.US, "#%06X", color.toArgb() and 0x00FFFFFF)

private fun parseColorHex(value: String): Color? {
    val hexValue = value.removePrefix("#")
    if (hexValue.length != 6) return null

    val rgb = hexValue.toLongOrNull(16) ?: return null
    return Color((0xFF000000L or rgb).toInt())
}
