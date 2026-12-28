package hu.maus145.dashboard.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hu.maus145.dashboard.data.DrivingProfileId
import hu.maus145.dashboard.data.TurretHomeMode
import hu.maus145.dashboard.domain.BatteryChemistry
import hu.maus145.dashboard.protocol.AuxCh3Mode
import hu.maus145.dashboard.protocol.AuxCh4Mode
import hu.maus145.dashboard.protocol.MixMode
import hu.maus145.dashboard.protocol.ProtocolConstants
import hu.maus145.dashboard.protocol.TuningFrame
import hu.maus145.dashboard.ui.TankUiState
import hu.maus145.dashboard.ui.components.SegmentedPillBar
import hu.maus145.dashboard.ui.theme.LocalMausColors
import hu.maus145.dashboard.ui.theme.TabularTelemetryStyle
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    uiState: TankUiState,
    onUpdateTuning: (DrivingProfileId, TuningFrame) -> Unit,
    onApplyProfile: (DrivingProfileId) -> Unit,
    onSaveCustomProfile: () -> Unit,
    onUpdateBatteryConfig: (BatteryChemistry, Float) -> Unit,
    onUpdateTurretHomeMode: (TurretHomeMode) -> Unit,
    onZeroTurretReference: () -> Unit,
    modifier: Modifier = Modifier
) {
    val mausColors = LocalMausColors.current
    val tuning = uiState.settings.activeTuning
    val hu = Locale.forLanguageTag("hu-HU")
    var showAdvanced by remember { mutableStateOf(false) }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Szegmentált Profil-választó + Mentés
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Hajtás Profil", style = MaterialTheme.typography.titleMedium)
            Text(
                text = if (uiState.isSyncingTuning) "Küldés…" else "● Szinkronban",
                style = TabularTelemetryStyle,
                color = if (uiState.isSyncingTuning) mausColors.warning else mausColors.positive
            )
        }

        val profIdx = when (uiState.settings.activeProfile) {
            DrivingProfileId.INDOOR -> 0
            DrivingProfileId.OUTDOOR -> 1
            DrivingProfileId.CUSTOM -> 2
        }
        SegmentedPillBar(
            options = listOf("Beltéri", "Kültéri", "Egyéni"),
            selectedIndex = profIdx,
            onSelect = { idx ->
                when (idx) {
                    0 -> onApplyProfile(DrivingProfileId.INDOOR)
                    1 -> onApplyProfile(DrivingProfileId.OUTDOOR)
                    else -> if (uiState.settings.customProfile != null) onApplyProfile(DrivingProfileId.CUSTOM) else onSaveCustomProfile()
                }
            }
        )

        Button(
            onClick = onSaveCustomProfile,
            colors = ButtonDefaults.buttonColors(containerColor = mausColors.petrol, contentColor = Color.White),
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)
        ) { Text("Mentés Egyéni profilként", color = Color.White) }

        // 2. Egyszerű, azonnali alapbeállítások + B irány: Live Drive Curve HUD
        var previewMaxSpd by remember(tuning.maxSpeedPct) { mutableFloatStateOf(tuning.maxSpeedPct.toFloat()) }
        var previewSlew by remember(tuning.slewRatePct) { mutableFloatStateOf(tuning.slewRatePct.toFloat()) }
        var previewDeadband by remember(tuning.deadbandUs) { mutableFloatStateOf(tuning.deadbandUs.toFloat()) }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, mausColors.outlineHairline)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Alapvető hajtásbeállítások", style = MaterialTheme.typography.titleMedium)

                LiveDriveCurveHud(
                    maxSpeedPct = previewMaxSpd.roundToInt(),
                    slewRatePct = previewSlew.roundToInt(),
                    deadbandUs = previewDeadband.roundToInt()
                )

                SmoothSliderParam(
                    label = "Végsebesség (MAX_SPD)",
                    externalValue = tuning.maxSpeedPct.toFloat(),
                    range = ProtocolConstants.MAX_SPD_MIN.toFloat()..ProtocolConstants.MAX_SPD_MAX.toFloat(),
                    valueFormatter = { v ->
                        val pct = v.roundToInt()
                        val rpm = (36000 * (pct / 100f)).roundToInt()
                        "$pct% ($rpm RPM)"
                    },
                    onDrag = { previewMaxSpd = it },
                    onCommit = { v ->
                        onUpdateTuning(DrivingProfileId.CUSTOM, tuning.copy(maxSpeedPct = v.roundToInt()))
                    }
                )

                SmoothSliderParam(
                    label = "Lágyindítás (SLEW_RATE)",
                    externalValue = tuning.slewRatePct.toFloat(),
                    range = 1f..100f,
                    valueFormatter = { v -> "${v.roundToInt()}%" },
                    onDrag = { previewSlew = it },
                    onCommit = { v ->
                        onUpdateTuning(DrivingProfileId.CUSTOM, tuning.copy(slewRatePct = v.roundToInt()))
                    }
                )

                SmoothSliderParam(
                    label = "Kormányzás arány (MIX_RATIO)",
                    externalValue = tuning.mixRatioPct.toFloat(),
                    range = 20f..100f,
                    valueFormatter = { v -> "${v.roundToInt()}%" },
                    onCommit = { v ->
                        onUpdateTuning(DrivingProfileId.CUSTOM, tuning.copy(mixRatioPct = v.roundToInt()))
                    }
                )

                SmoothSliderParam(
                    label = "Botkormány holtsáv (DEADBAND)",
                    externalValue = tuning.deadbandUs.toFloat(),
                    range = 0f..50f,
                    valueFormatter = { v -> "±${v.roundToInt()} µs" },
                    onDrag = { previewDeadband = it },
                    onCommit = { v ->
                        onUpdateTuning(DrivingProfileId.CUSTOM, tuning.copy(deadbandUs = v.roundToInt()))
                    }
                )

                ToggleRow("Bal lánctalp fordítás (D6)", tuning.revLeft) {
                    onUpdateTuning(DrivingProfileId.CUSTOM, tuning.copy(revLeft = it))
                }
                ToggleRow("Jobb lánctalp fordítás (D7)", tuning.revRight) {
                    onUpdateTuning(DrivingProfileId.CUSTOM, tuning.copy(revRight = it))
                }
            }
        }

        // 3. Összecsukható Haladó beállítások (Trim, CS1/2 csere, CH3/CH4, Akku, Torony Home)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, mausColors.outlineHairline)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clickable { showAdvanced = !showAdvanced },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Haladó beállítások", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Trim, keverés, CH3/CH4 mód, A0 V_CAL, Torony Home",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = if (showAdvanced) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = mausColors.steelCyan
                    )
                }

                AnimatedVisibility(visible = showAdvanced) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SmoothSliderParam(
                            label = "CH1 Gáz Trim",
                            externalValue = tuning.ch1TrimUs.toFloat(),
                            range = -100f..100f,
                            valueFormatter = { v -> "${v.roundToInt()} µs" },
                            onCommit = { v ->
                                onUpdateTuning(DrivingProfileId.CUSTOM, tuning.copy(ch1TrimUs = v.roundToInt()))
                            }
                        )
                        SmoothSliderParam(
                            label = "CH2 Kormány Trim",
                            externalValue = tuning.ch2TrimUs.toFloat(),
                            range = -100f..100f,
                            valueFormatter = { v -> "${v.roundToInt()} µs" },
                            onCommit = { v ->
                                onUpdateTuning(DrivingProfileId.CUSTOM, tuning.copy(ch2TrimUs = v.roundToInt()))
                            }
                        )

                        SegmentedPillBar(
                            options = listOf("Egykaros (CH1±CH2)", "Kétkaros független"),
                            selectedIndex = if (tuning.mixMode == MixMode.SINGLE_STICK) 0 else 1,
                            onSelect = { idx ->
                                onUpdateTuning(
                                    DrivingProfileId.CUSTOM,
                                    tuning.copy(mixMode = if (idx == 0) MixMode.SINGLE_STICK else MixMode.DUAL_STICK)
                                )
                            }
                        )

                        ToggleRow("CH1 / CH2 bemenet-csere", tuning.swapCh1Ch2) {
                            onUpdateTuning(DrivingProfileId.CUSTOM, tuning.copy(swapCh1Ch2 = it))
                        }

                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val next = if (tuning.auxCh3 == AuxCh3Mode.KILL_SWITCH) AuxCh3Mode.FAILSAFE_ARM else AuxCh3Mode.KILL_SWITCH
                                    onUpdateTuning(DrivingProfileId.CUSTOM, tuning.copy(auxCh3 = next))
                                },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            ) { Text("CH3: ${if (tuning.auxCh3 == AuxCh3Mode.KILL_SWITCH) "Kill Switch" else "Fail-Safe"}") }

                            OutlinedButton(
                                onClick = {
                                    val next = if (tuning.auxCh4 == AuxCh4Mode.TBS5_SOUND_TRIGGER) AuxCh4Mode.TURRET_SPINDLE_D9 else AuxCh4Mode.TBS5_SOUND_TRIGGER
                                    onUpdateTuning(DrivingProfileId.CUSTOM, tuning.copy(auxCh4 = next))
                                },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            ) { Text("CH4: ${if (tuning.auxCh4 == AuxCh4Mode.TBS5_SOUND_TRIGGER) "TBS5 Hang" else "Torony D9"}") }
                        }

                        SegmentedPillBar(
                            options = listOf("2S LiPo", "3S LiPo", "12 V Pb", "10S NiMH"),
                            selectedIndex = uiState.settings.batteryChemistry.ordinal,
                            onSelect = { idx ->
                                onUpdateBatteryConfig(BatteryChemistry.entries[idx], uiState.settings.vCalFactor)
                            }
                        )

                        SmoothSliderParam(
                            label = "A0 Kalibráció (V_CAL)",
                            externalValue = uiState.settings.vCalFactor,
                            range = 0.85f..1.15f,
                            valueFormatter = { v -> String.format(hu, "%.2f×", v) },
                            onCommit = { v -> onUpdateBatteryConfig(uiState.settings.batteryChemistry, v) }
                        )

                        SegmentedPillBar(
                            options = listOf("Szervó 1500 µs", "Orsó (időalapú)"),
                            selectedIndex = uiState.settings.turretHomeMode.ordinal,
                            onSelect = { idx -> onUpdateTurretHomeMode(TurretHomeMode.entries[idx]) }
                        )

                        Button(
                            onClick = onZeroTurretReference,
                            colors = ButtonDefaults.buttonColors(containerColor = mausColors.petrol, contentColor = Color.White),
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)
                        ) { Text("Aktuális torony pozíció = 0°", color = Color.White) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun LiveDriveCurveHud(
    maxSpeedPct: Int,
    slewRatePct: Int,
    deadbandUs: Int
) {
    val mausColors = LocalMausColors.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, mausColors.outlineHairline)
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Élő Gázrámpa & Holtsáv HUD", style = TabularTelemetryStyle.copy(fontSize = 11.sp), color = mausColors.steelCyan)
                Text("Plafon $maxSpeedPct% • Rámpa $slewRatePct%", style = TabularTelemetryStyle.copy(fontSize = 10.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Canvas(modifier = Modifier.fillMaxWidth().height(72.dp)) {
                val w = size.width
                val h = size.height
                val baseLineY = h - 8.dp.toPx()
                val topY = 8.dp.toPx()
                val usableH = baseLineY - topY

                // Alaprács
                drawLine(mausColors.outlineHairline, Offset(0f, baseLineY), Offset(w, baseLineY), strokeWidth = 1f)
                drawLine(mausColors.outlineHairline.copy(alpha = 0.5f), Offset(0f, topY), Offset(w, topY), strokeWidth = 1f)

                val deadFrac = (deadbandUs / 50f) * 0.22f
                val deadX = w * deadFrac
                val rampSpan = (1f - slewRatePct / 100f) * 0.65f + 0.12f
                val plateauX = (deadX + w * rampSpan).coerceAtMost(w * 0.96f)
                val targetY = baseLineY - usableH * (maxSpeedPct / 100f)

                // Holtsáv sárga zóna
                if (deadX > 2f) {
                    drawRect(
                        color = mausColors.warning.copy(alpha = 0.16f),
                        topLeft = Offset(0f, topY),
                        size = androidx.compose.ui.geometry.Size(deadX, usableH)
                    )
                }

                val curvePath = Path().apply {
                    moveTo(0f, baseLineY)
                    lineTo(deadX, baseLineY)
                    lineTo(plateauX, targetY)
                    lineTo(w, targetY)
                }
                drawPath(
                    path = curvePath,
                    color = mausColors.steelCyan,
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }
    }
}

@Composable
private fun SmoothSliderParam(
    label: String,
    externalValue: Float,
    range: ClosedFloatingPointRange<Float>,
    valueFormatter: (Float) -> String,
    onDrag: (Float) -> Unit = {},
    onCommit: (Float) -> Unit
) {
    val mausColors = LocalMausColors.current
    var localValue by remember(externalValue) { mutableFloatStateOf(externalValue) }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            )
            Text(valueFormatter(localValue), style = TabularTelemetryStyle, color = mausColors.steelCyan)
        }
        Slider(
            value = localValue,
            onValueChange = {
                localValue = it
                onDrag(it)
            },
            onValueChangeFinished = { onCommit(localValue) },
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = mausColors.steelCyan,
                activeTrackColor = mausColors.petrol,
                inactiveTrackColor = mausColors.outlineHairline
            )
        )
    }
}
