package hu.maus145.dashboard.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hu.maus145.dashboard.protocol.Ek2Mode
import hu.maus145.dashboard.protocol.Ek2Target
import hu.maus145.dashboard.transport.TransportMode
import hu.maus145.dashboard.ui.TankUiState
import hu.maus145.dashboard.ui.components.ActionTile
import hu.maus145.dashboard.ui.components.HeroTankStage
import hu.maus145.dashboard.ui.components.PwmOscilloscopeCanvas
import hu.maus145.dashboard.ui.components.RotaryPwmDial
import hu.maus145.dashboard.ui.components.SegmentedPillBar
import hu.maus145.dashboard.ui.components.VirtualTwoAxisJoystick
import hu.maus145.dashboard.ui.theme.LocalMausColors
import hu.maus145.dashboard.ui.theme.TabularTelemetryStyle
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ControlTestScreen(
    uiState: TankUiState,
    isLandscape: Boolean = false,
    onVirtualSticksChanged: (Int, Int) -> Unit,
    onTurretHoldChanged: (Int) -> Unit,
    onFireCannon: () -> Unit,
    onMgHoldChanged: (Boolean) -> Unit,
    onToggleCh3KillSwitch: () -> Unit,
    onToggleLogicBatteryLow: () -> Unit,
    onToggleSimAudioMute: () -> Unit,
    onStartTurretHome: () -> Unit,
    onToggleAutoDrive: (Boolean) -> Unit,
    onStartAutoFire: () -> Unit,
    onStartPreFlight: (Boolean) -> Unit,
    onSimulateVoltageSag: () -> Unit,
    onSimulateFailSafe: () -> Unit,
    onSetEk2Mode: (Ek2Mode) -> Unit,
    onSetEk2Target: (Ek2Target) -> Unit,
    onSetEk2PulseX10: (Int) -> Unit,
    onSetEk2SweepSpeed: (Int) -> Unit,
    onSetD9SafeClamp: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val mausColors = LocalMausColors.current
    val isD9 = uiState.ek2Target == Ek2Target.D9_TURRET_SPINDLE
    val isLiveHc05 = uiState.transportMode == TransportMode.HC05_LIVE
    var showUnlockD9Dialog by remember { mutableStateOf(false) }
    var pendingElevatedAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var subTab by remember { mutableIntStateOf(0) }

    if (pendingElevatedAction != null) {
        AlertDialog(
            onDismissRequest = { pendingElevatedAction = null },
            title = { Text("Emelt lánctalp megerősítése (R01/R03)") },
            text = {
                Text("Éles HC-05 módban a két 3000 KV motor meg fog indulni! Győződj meg róla, hogy az E-100 lánctalpai el vannak emelve a talajtól.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        val action = pendingElevatedAction
                        pendingElevatedAction = null
                        action?.invoke()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = mausColors.petrol, contentColor = Color.White)
                ) { Text("Emelve van, Indítás", color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { pendingElevatedAction = null }) { Text("Mégse") }
            }
        )
    }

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

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SegmentedPillBar(
            options = listOf("Szimulátor", "EK2-0939 Teszter"),
            selectedIndex = subTab,
            onSelect = { subTab = it }
        )

        if (subTab == 0) {
            val stageSection: @Composable () -> Unit = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    HeroTankStage(
                        d6Us = uiState.telemetry.d6Us,
                        d7Us = uiState.telemetry.d7Us,
                        d9Us = uiState.d9Us,
                        cannonShotCounter = uiState.cannonShotCounter,
                        isMgFiring = uiState.isMgFiring,
                        isEstopActive = uiState.isEstopActive,
                        isLandscape = isLandscape,
                        topStartOverlay = if (!isLiveHc05) {
                            {
                                Surface(
                                    onClick = onToggleCh3KillSwitch,
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (uiState.virtualCh3KillActive) mausColors.error.copy(alpha = 0.85f) else Color(0xCC0B0D0E),
                                    border = BorderStroke(1.dp, if (uiState.virtualCh3KillActive) mausColors.error else mausColors.outlineHairline)
                                ) {
                                    Text(
                                        text = if (uiState.virtualCh3KillActive) "CH3 KILL: BE" else "CH3 Kill",
                                        style = TabularTelemetryStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                                        color = if (uiState.virtualCh3KillActive) Color.White else mausColors.steelCyan,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        } else null,
                        bottomEndOverlay = {
                            Surface(
                                onClick = { if (!uiState.isEstopActive) onStartTurretHome() },
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xCC0B0D0E),
                                border = BorderStroke(1.dp, mausColors.steelCyan.copy(alpha = 0.6f))
                            ) {
                                Text(
                                    text = "Torony 0°",
                                    style = TabularTelemetryStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                                    color = mausColors.steelCyan,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                )
                            }
                        }
                    )
                    if (uiState.smartStatusText.isNotBlank()) {
                        Text(
                            text = uiState.smartStatusText,
                            style = TabularTelemetryStyle.copy(fontSize = 11.sp),
                            color = mausColors.steelCyan
                        )
                    }
                    if (!isLiveHc05) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onToggleCh3KillSwitch,
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (uiState.virtualCh3KillActive) mausColors.error.copy(alpha = 0.22f) else Color.Transparent,
                                    contentColor = if (uiState.virtualCh3KillActive) mausColors.error else MaterialTheme.colorScheme.onSurface
                                ),
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            ) { Text(if (uiState.virtualCh3KillActive) "CH3 Kill: BE" else "CH3 Kill") }

                            OutlinedButton(
                                onClick = onSimulateVoltageSag,
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            ) { Text("VMIN esés") }

                            OutlinedButton(
                                onClick = onToggleLogicBatteryLow,
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (uiState.isLogicBatteryLowSimulated) mausColors.error.copy(alpha = 0.22f) else Color.Transparent,
                                    contentColor = if (uiState.isLogicBatteryLowSimulated) mausColors.error else MaterialTheme.colorScheme.onSurface
                                ),
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            ) { Text(if (uiState.isLogicBatteryLowSimulated) "Vezérlőakku: MERÜLT" else "Vezérlőakku merül") }

                            OutlinedButton(
                                onClick = onSimulateFailSafe,
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            ) { Text("Fail-Safe") }
                        }
                    }
                }
            }

            val controlsSection: @Composable () -> Unit = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, mausColors.outlineHairline)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            VirtualTwoAxisJoystick(
                                enabled = !uiState.isEstopActive && !isLiveHc05,
                                onSticksChanged = onVirtualSticksChanged
                            )
                            if (isLiveHc05) {
                                Text(
                                    text = "Éles HC-05 módban a botkormány le van tiltva (R05 — hardver R617FS vezérel).",
                                    style = TabularTelemetryStyle.copy(fontSize = 11.sp),
                                    color = mausColors.warning
                                )
                            }
                        }
                    }

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, mausColors.outlineHairline)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Torony (D9) & Fegyverzet", style = MaterialTheme.typography.titleSmall)
                                IconButton(
                                    onClick = onToggleSimAudioMute,
                                    modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                ) {
                                    Icon(
                                        imageVector = if (uiState.isSimAudioMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                        contentDescription = "Szimulátor hang némítása",
                                        tint = if (uiState.isSimAudioMuted) MaterialTheme.colorScheme.onSurfaceVariant else mausColors.steelCyan
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                HoldButton(
                                    label = "◄ Torony Bal",
                                    enabled = !uiState.isEstopActive,
                                    activeColor = mausColors.steelCyan,
                                    onHoldChanged = { held -> onTurretHoldChanged(if (held) -1 else 0) },
                                    modifier = Modifier.weight(1f)
                                )
                                HoldButton(
                                    label = "Torony Jobb ►",
                                    enabled = !uiState.isEstopActive,
                                    activeColor = mausColors.steelCyan,
                                    onHoldChanged = { held -> onTurretHoldChanged(if (held) 1 else 0) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = onFireCannon,
                                    enabled = !uiState.isEstopActive,
                                    colors = ButtonDefaults.buttonColors(containerColor = mausColors.petrol, contentColor = Color.White),
                                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)
                                ) { Text("Fő löveg (128mm)", color = Color.White) }
                                HoldButton(
                                    label = "Géppuska (Hold)",
                                    enabled = !uiState.isEstopActive,
                                    activeColor = mausColors.warning,
                                    onHoldChanged = onMgHoldChanged,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ActionTile(
                            title = "Torony 0°",
                            subtitle = "Home pozíció",
                            icon = Icons.Default.CenterFocusStrong,
                            isActive = false,
                            activeColor = mausColors.steelCyan,
                            enabled = !uiState.isEstopActive,
                            onClick = onStartTurretHome,
                            modifier = Modifier.weight(1f)
                        )
                        ActionTile(
                            title = "Auto Menet",
                            subtitle = if (uiState.isAutoDriveActive) "Fut (leállít)" else "4s szinkron teszt",
                            icon = Icons.Default.DirectionsCar,
                            isActive = uiState.isAutoDriveActive,
                            activeColor = mausColors.positive,
                            enabled = !uiState.isEstopActive,
                            onClick = {
                                if (isLiveHc05 && !uiState.isAutoDriveActive) {
                                    pendingElevatedAction = { onToggleAutoDrive(true) }
                                } else {
                                    onToggleAutoDrive(true)
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, mausColors.outlineHairline)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Torony (D9) & Fegyverzet", style = MaterialTheme.typography.titleSmall)
                                IconButton(
                                    onClick = onToggleSimAudioMute,
                                    modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                ) {
                                    Icon(
                                        imageVector = if (uiState.isSimAudioMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                        contentDescription = "Szimulátor hang némítása",
                                        tint = if (uiState.isSimAudioMuted) MaterialTheme.colorScheme.onSurfaceVariant else mausColors.steelCyan
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                HoldButton(
                                    label = "◄ Torony Bal",
                                    enabled = !uiState.isEstopActive,
                                    activeColor = mausColors.steelCyan,
                                    onHoldChanged = { held -> onTurretHoldChanged(if (held) -1 else 0) },
                                    modifier = Modifier.weight(1f)
                                )
                                HoldButton(
                                    label = "Torony Jobb ►",
                                    enabled = !uiState.isEstopActive,
                                    activeColor = mausColors.steelCyan,
                                    onHoldChanged = { held -> onTurretHoldChanged(if (held) 1 else 0) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = onFireCannon,
                                    enabled = !uiState.isEstopActive,
                                    colors = ButtonDefaults.buttonColors(containerColor = mausColors.petrol, contentColor = Color.White),
                                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)
                                ) { Text("Fő löveg (128mm)", color = Color.White) }
                                HoldButton(
                                    label = "Géppuska (Hold)",
                                    enabled = !uiState.isEstopActive,
                                    activeColor = mausColors.warning,
                                    onHoldChanged = onMgHoldChanged,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ActionTile(
                            title = "Auto Lövés",
                            subtitle = "Fő + Géppuska",
                            icon = Icons.Default.RocketLaunch,
                            isActive = uiState.isMgFiring,
                            activeColor = mausColors.warning,
                            enabled = !uiState.isEstopActive,
                            onClick = onStartAutoFire,
                            modifier = Modifier.weight(1f)
                        )
                        ActionTile(
                            title = "Pre-Flight",
                            subtitle = "Teljes szekvencia",
                            icon = Icons.Default.Bolt,
                            isActive = uiState.isPreFlightRunning,
                            activeColor = mausColors.steelCyan,
                            enabled = !uiState.isEstopActive,
                            onClick = {
                                if (isLiveHc05) {
                                    pendingElevatedAction = { onStartPreFlight(true) }
                                } else {
                                    onStartPreFlight(true)
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            if (isLandscape) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) { stageSection() }
                    Column(modifier = Modifier.weight(1f)) { controlsSection() }
                }
            } else {
                stageSection()
                controlsSection()
            }
        } else {
            // 1. EK2-0939 Hardveres Szervoteszter emulátor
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
                        Text("EK2-0939 Rotary Dial", style = MaterialTheme.typography.titleMedium)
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
}

@Composable
private fun HoldButton(
    label: String,
    enabled: Boolean,
    activeColor: Color,
    onHoldChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var pressed by remember { mutableStateOf(false) }
    val mausColors = LocalMausColors.current
    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures(
                    onPress = {
                        pressed = true
                        onHoldChanged(true)
                        try {
                            tryAwaitRelease()
                        } finally {
                            pressed = false
                            onHoldChanged(false)
                        }
                    }
                )
            },
        shape = RoundedCornerShape(12.dp),
        color = if (pressed) activeColor.copy(alpha = 0.25f) else MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, if (pressed) activeColor else mausColors.outlineHairline)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (!enabled) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                else if (pressed) activeColor else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
