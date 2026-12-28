package hu.maus145.dashboard.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import hu.maus145.dashboard.protocol.Ek2Mode
import hu.maus145.dashboard.protocol.Ek2Target
import hu.maus145.dashboard.ui.TankUiState
import hu.maus145.dashboard.ui.components.PwmOscilloscopeCanvas
import hu.maus145.dashboard.ui.components.RotaryPwmDial
import hu.maus145.dashboard.ui.components.SegmentedPillBar
import hu.maus145.dashboard.ui.theme.LocalMausColors
import hu.maus145.dashboard.ui.theme.TabularTelemetryStyle
import kotlin.math.roundToInt

/** EK2-0939 szervoteszter: egy kimenet kézi vagy automatikus mozgatása, a D9 orsó védelmével (R02). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ServoTester(
    uiState: TankUiState,
    onSetEk2Mode: (Ek2Mode) -> Unit,
    onSetEk2Target: (Ek2Target) -> Unit,
    onSetEk2PulseX10: (Int) -> Unit,
    onSetEk2SweepSpeed: (Int) -> Unit,
    onSetD9SafeClamp: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val mausColors = LocalMausColors.current
    val isD9 = uiState.ek2Target == Ek2Target.D9_TURRET_SPINDLE
    var showUnlockD9Dialog by remember { mutableStateOf(false) }

    if (showUnlockD9Dialog) {
        AlertDialog(
            onDismissRequest = { showUnlockD9Dialog = false },
            title = { Text("D9 biztonsági korlát feloldása") },
            text = {
                Text("A 1400–1600 µs korlát feloldásával a menetes orsó végállás-ütközést és menetszakadást szenvedhet. Csak saját felelősségre oldd fel!")
            },
            confirmButton = {
                Button(
                    onClick = { showUnlockD9Dialog = false; onSetD9SafeClamp(false) },
                    colors = ButtonDefaults.buttonColors(containerColor = mausColors.error, contentColor = Color.White)
                ) { Text("Feloldás", color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { showUnlockD9Dialog = false }) { Text("Mégse") }
            }
        )
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (isD9) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = mausColors.warning.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, mausColors.warning)
            ) {
                Text(
                    text = "FIGYELEM — D9 Torony / Orsó! Indulás N = 1500 µs-ról, óvatos 1400–1600 µs tartományban.",
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold)
                )
            }
        }

        SegmentedPillBar(
            options = listOf("Mind", "D6 Bal", "D7 Jobb", "D8 Hang", "D9 Orsó"),
            selectedIndex = uiState.ek2Target.ordinal,
            onSelect = { idx -> onSetEk2Target(Ek2Target.entries[idx]) }
        )

        SegmentedPillBar(
            options = listOf("KI", "N (1500)", "M (Kézi)", if (isD9 && uiState.d9SafeClamp) "TO Tiltva" else "TO Sweep"),
            selectedIndex = uiState.ek2Mode.ordinal,
            onSelect = { idx ->
                val targetMode = Ek2Mode.entries[idx]
                if (!uiState.isEstopActive && !(isD9 && uiState.d9SafeClamp && targetMode == Ek2Mode.TO_SWEEP)) {
                    onSetEk2Mode(targetMode)
                }
            }
        )

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, mausColors.outlineHairline)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("EK2-0939 szervoteszter", style = MaterialTheme.typography.titleMedium)
                    val ledColor = when (uiState.ek2Mode) {
                        Ek2Mode.OFF -> MaterialTheme.colorScheme.outline
                        Ek2Mode.NEUTRAL -> mausColors.positive
                        Ek2Mode.MANUAL -> mausColors.steelCyan
                        Ek2Mode.TO_SWEEP -> mausColors.warning
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(modifier = Modifier.size(10.dp).background(ledColor, CircleShape))
                        Text(uiState.ek2Mode.name, style = TabularTelemetryStyle)
                    }
                }

                val minX10 = if (isD9 && uiState.d9SafeClamp) 140 else 80
                val maxX10 = if (isD9 && uiState.d9SafeClamp) 160 else 220

                RotaryPwmDial(
                    pulseX10Us = uiState.ek2PulseX10Us.coerceIn(minX10, maxX10),
                    minX10 = minX10,
                    maxX10 = maxX10,
                    isD9Protected = isD9 && uiState.d9SafeClamp,
                    enabled = !uiState.isEstopActive,
                    onPulseChanged = onSetEk2PulseX10
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(onClick = { onSetEk2PulseX10(uiState.ek2PulseX10Us - 10) }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) { Text("-100") }
                    OutlinedButton(onClick = { onSetEk2PulseX10(uiState.ek2PulseX10Us - 1) }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) { Text("-10") }
                    Button(
                        onClick = { onSetEk2PulseX10(150) },
                        colors = ButtonDefaults.buttonColors(containerColor = mausColors.petrol, contentColor = Color.White),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) { Text("1500 µs", color = Color.White) }
                    OutlinedButton(onClick = { onSetEk2PulseX10(uiState.ek2PulseX10Us + 1) }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) { Text("+10") }
                    OutlinedButton(onClick = { onSetEk2PulseX10(uiState.ek2PulseX10Us + 10) }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) { Text("+100") }
                }

                if (isD9) {
                    Row(
                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("D9 védelem (1400–1600 µs)", modifier = Modifier.weight(1f))
                        Switch(
                            checked = uiState.d9SafeClamp,
                            onCheckedChange = { checked ->
                                if (checked) onSetD9SafeClamp(true)
                                else showUnlockD9Dialog = true
                            }
                        )
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Sweep sebesség (TO)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${uiState.ek2SweepSpeed}%", style = TabularTelemetryStyle)
                }
                Slider(
                    value = uiState.ek2SweepSpeed.toFloat(),
                    onValueChange = { onSetEk2SweepSpeed(it.roundToInt()) },
                    valueRange = 1f..100f
                )
            }
        }

        val activeUs = if (uiState.ek2Mode != Ek2Mode.OFF) uiState.ek2PulseX10Us * 10 else uiState.telemetry.d6Us
        PwmOscilloscopeCanvas(
            activePulseUs = activeUs,
            isSweepMode = uiState.ek2Mode == Ek2Mode.TO_SWEEP
        )
    }
}
