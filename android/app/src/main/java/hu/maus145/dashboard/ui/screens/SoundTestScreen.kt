package hu.maus145.dashboard.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hu.maus145.dashboard.ui.TankUiState
import hu.maus145.dashboard.ui.theme.LocalMausColors
import hu.maus145.dashboard.ui.theme.TabularTelemetryStyle

private data class SoundPadSpec(
    val pos: Int,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val isHold: Boolean
)

private val SOUND_PADS = listOf(
    SoundPadSpec(1, "Motor Indít", "Pos 1 • Trigger", Icons.Filled.PowerSettingsNew, false),
    SoundPadSpec(2, "Gázfröccs", "Pos 2 • Trigger", Icons.Filled.Speed, false),
    SoundPadSpec(3, "128mm Ágyú", "Pos 3 • Trigger", Icons.Filled.GpsFixed, false),
    SoundPadSpec(4, "Torony", "Pos 4 • Hold", Icons.AutoMirrored.Filled.RotateRight, true),
    SoundPadSpec(5, "MG-34 Géppuska", "Pos 5 • Hold", Icons.Filled.Bolt, true),
    SoundPadSpec(6, "Kürt / Jelzés", "Pos 6 • Trigger", Icons.Filled.NotificationsActive, false)
)

private val VOLUME_PADS = listOf(
    SoundPadSpec(12, "Hangerő −", "Pos 12 • Hold", Icons.AutoMirrored.Filled.VolumeDown, true),
    SoundPadSpec(11, "Hangerő +", "Pos 11 • Hold", Icons.AutoMirrored.Filled.VolumeUp, true)
)

@Composable
fun SoundTestScreen(
    uiState: TankUiState,
    onTriggerSound: (Int) -> Unit,
    onHoldSoundChanged: (Int, Boolean) -> Unit,
    onClearUartLog: () -> Unit,
    modifier: Modifier = Modifier
) {
    val mausColors = LocalMausColors.current
    val haptic = LocalHapticFeedback.current
    var expandUart by remember { mutableStateOf(false) }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Benedini TBS5 II Soundboard (D8)", style = MaterialTheme.typography.titleMedium)

        // A irány: Élő D8 Encoder PWM sáv közvetlenül a padok fölött
        val activePos = uiState.activeBenediniHoldPos ?: uiState.telemetry.benediniPos
        val activePwmUs = 1120 + (activePos - 1).coerceIn(0, 11) * 70
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, mausColors.outlineHairline)
        ) {
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("D8 Encoder Sáv (Pos 1–12)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = "P$activePos • $activePwmUs µs",
                        style = TabularTelemetryStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                        color = if (uiState.activeBenediniHoldPos != null) mausColors.warning else mausColors.steelCyan
                    )
                }
                (1..12).chunked(6).forEach { rowPos ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        rowPos.forEach { pos ->
                            val selected = uiState.telemetry.benediniPos == pos || uiState.activeBenediniHoldPos == pos
                            Surface(
                                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 32.dp),
                                shape = RoundedCornerShape(8.dp),
                                color = if (selected) mausColors.petrol else MaterialTheme.colorScheme.background,
                                border = BorderStroke(1.dp, if (selected) mausColors.steelCyan else mausColors.outlineHairline)
                            ) {
                                Text(
                                    text = "P$pos",
                                    modifier = Modifier.padding(vertical = 6.dp),
                                    textAlign = TextAlign.Center,
                                    style = TabularTelemetryStyle.copy(
                                        fontSize = 11.sp,
                                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2 oszlopos szimmetrikus MPC Pad-rács (3×2) + dedikált Hangerő sor (1×2)
        (SOUND_PADS.chunked(2) + listOf(VOLUME_PADS)).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rowItems.forEach { pad ->
                    val isHeld = uiState.activeBenediniHoldPos == pad.pos
                    val bgColor = when {
                        isHeld -> mausColors.warning
                        !pad.isHold -> mausColors.petrol.copy(alpha = 0.35f)
                        else -> MaterialTheme.colorScheme.surface
                    }
                    val borderColor = when {
                        isHeld -> mausColors.warning
                        !pad.isHold -> mausColors.steelCyan
                        else -> mausColors.warning.copy(alpha = 0.45f)
                    }
                    val contentColor = if (isHeld) Color.Black else MaterialTheme.colorScheme.onSurface

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = bgColor,
                        border = BorderStroke(1.dp, borderColor),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 76.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .pointerInput(uiState.isEstopActive, pad.pos, pad.isHold) {
                                detectTapGestures(
                                    onPress = {
                                        if (uiState.isEstopActive) return@detectTapGestures
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        if (pad.isHold) {
                                            onHoldSoundChanged(pad.pos, true)
                                            tryAwaitRelease()
                                            onHoldSoundChanged(pad.pos, false)
                                        } else {
                                            onTriggerSound(pad.pos)
                                        }
                                    }
                                )
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .background(
                                        (if (isHeld) Color.Black else mausColors.steelCyan).copy(alpha = 0.16f),
                                        CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = pad.icon,
                                    contentDescription = pad.title,
                                    tint = if (isHeld) Color.Black else mausColors.steelCyan,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = pad.title,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = contentColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (isHeld) "AKTÍV (HOLD)" else pad.subtitle,
                                    style = TabularTelemetryStyle.copy(fontSize = 10.sp),
                                    color = if (isHeld) Color.Black else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
                if (rowItems.size == 1) {
                    Box(modifier = Modifier.weight(1f))
                }
            }
        }

        // Összecsukható 9600 bps UART Terminál
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, mausColors.outlineHairline)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clickable { expandUart = !expandUart },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "9600 bps UART Stream (${uiState.uartLog.size})",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = onClearUartLog, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                            Text("Törlés")
                        }
                        Icon(
                            imageVector = if (expandUart) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = null,
                            tint = mausColors.steelCyan
                        )
                    }
                }
                AnimatedVisibility(visible = expandUart) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val lines = if (uiState.uartLog.isEmpty()) listOf("Nincs UART csomag.") else uiState.uartLog.takeLast(10)
                        lines.forEach { line ->
                            Text(line, style = TabularTelemetryStyle.copy(fontSize = 11.sp), color = mausColors.positive)
                        }
                    }
                }
            }
        }
    }
}
