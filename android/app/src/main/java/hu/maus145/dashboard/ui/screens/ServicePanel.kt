package hu.maus145.dashboard.ui.screens

import android.content.Intent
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hu.maus145.dashboard.protocol.Ek2Mode
import hu.maus145.dashboard.protocol.Ek2Target
import hu.maus145.dashboard.transport.TransportMode
import hu.maus145.dashboard.ui.LogLevel
import hu.maus145.dashboard.ui.TankUiState
import hu.maus145.dashboard.ui.theme.LocalMausColors
import hu.maus145.dashboard.ui.theme.TabularTelemetryStyle

/** Szerviz: a padteszt eszközei, a szimulátoros próbák és az eseménynapló. */
@Composable
fun ServicePanel(
    uiState: TankUiState,
    actions: ServiceActions,
    onOpenWiringGuide: () -> Unit
) {
    val mausColors = LocalMausColors.current
    val isLive = uiState.transportMode == TransportMode.HC05_LIVE
    var pendingElevatedAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    pendingElevatedAction?.let { action ->
        AlertDialog(
            onDismissRequest = { pendingElevatedAction = null },
            title = { Text("Emelt lánctalp megerősítése") },
            text = { Text("Éles módban a két hajtómotor meg fog indulni. Emeld fel a tankot, hogy a lánctalpak szabadon forogjanak.") },
            confirmButton = {
                Button(
                    onClick = {
                        pendingElevatedAction = null
                        action()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = mausColors.petrol, contentColor = Color.White)
                ) { Text("Emelve van, indítás") }
            },
            dismissButton = { TextButton(onClick = { pendingElevatedAction = null }) { Text("Mégse") } }
        )
    }
    fun withRaisedTracks(action: () -> Unit) {
        if (isLive) pendingElevatedAction = action else action()
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ServiceCard("Mérések") {
            val telemetry = uiState.telemetry
            Text(
                text = "D6: ${telemetry.d6Us} µs • D7: ${telemetry.d7Us} µs • D9: ${uiState.d9Us} µs • FS: ${telemetry.failSafeCount}",
                style = TabularTelemetryStyle
            )
            ButtonRow {
                ServiceButton("VMIN nullázása", actions.onResetVmin)
                ServiceButton("Kapcsolási rajz", onOpenWiringGuide)
            }
        }

        ServiceCard("Próbák") {
            Text(uiState.smartStatusText, style = TabularTelemetryStyle, color = mausColors.steelCyan)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HoldButton(
                    label = "◄ Torony balra",
                    enabled = !uiState.isEstopActive,
                    activeColor = mausColors.steelCyan,
                    onHoldChanged = { held -> actions.onTurretHoldChanged(if (held) -1 else 0) },
                    modifier = Modifier.weight(1f)
                )
                HoldButton(
                    label = "Torony jobbra ►",
                    enabled = !uiState.isEstopActive,
                    activeColor = mausColors.steelCyan,
                    onHoldChanged = { held -> actions.onTurretHoldChanged(if (held) 1 else 0) },
                    modifier = Modifier.weight(1f)
                )
            }
            ButtonRow {
                val enabled = !uiState.isEstopActive
                ServiceButton("Torony 0°", actions.onStartTurretHome, enabled)
                ServiceButton(
                    label = if (uiState.isAutoDriveActive) "Auto menet leállítása" else "Auto menet",
                    onClick = {
                        if (uiState.isAutoDriveActive) actions.onToggleAutoDrive() else withRaisedTracks(actions.onToggleAutoDrive)
                    },
                    enabled = enabled,
                    isActive = uiState.isAutoDriveActive
                )
                ServiceButton("Auto lövés", actions.onStartAutoFire, enabled, isActive = uiState.isMgFiring)
                ServiceButton("Pre-Flight", { withRaisedTracks(actions.onStartPreFlight) }, enabled, isActive = uiState.isPreFlightRunning)
            }
        }

        if (!isLive) {
            ServiceCard("Hibák szimulálása") {
                ButtonRow {
                    ServiceButton("CH3 leállító", actions.onToggleCh3KillSwitch, isActive = uiState.virtualCh3KillActive)
                    ServiceButton("Hajtásakku esése", actions.onSimulateVoltageSag)
                    ServiceButton("Vezérlőakku merül", actions.onToggleLogicBatteryLow, isActive = uiState.isLogicBatteryLowSimulated)
                    ServiceButton("Jelvesztés", actions.onSimulateFailSafe)
                    ServiceButton(
                        if (uiState.isSimAudioMuted) "Szimulátorhang: ki" else "Szimulátorhang: be",
                        actions.onToggleSimAudioMute
                    )
                }
            }
        }

        ServoTester(
            uiState = uiState,
            onSetEk2Mode = actions.onSetEk2Mode,
            onSetEk2Target = actions.onSetEk2Target,
            onSetEk2PulseX10 = actions.onSetEk2PulseX10,
            onSetEk2SweepSpeed = actions.onSetEk2SweepSpeed,
            onSetD9SafeClamp = actions.onSetD9SafeClamp
        )

        EventLogCard(uiState, actions.onClearEventLog, actions.buildCsv)
    }
}

class ServiceActions(
    val onResetVmin: () -> Unit,
    val onTurretHoldChanged: (Int) -> Unit,
    val onStartTurretHome: () -> Unit,
    /** Éles módban csak az emelt lánctalp megerősítése után hívható. */
    val onToggleAutoDrive: () -> Unit,
    val onStartAutoFire: () -> Unit,
    /** Éles módban csak az emelt lánctalp megerősítése után hívható. */
    val onStartPreFlight: () -> Unit,
    val onToggleCh3KillSwitch: () -> Unit,
    val onSimulateVoltageSag: () -> Unit,
    val onToggleLogicBatteryLow: () -> Unit,
    val onSimulateFailSafe: () -> Unit,
    val onToggleSimAudioMute: () -> Unit,
    val onSetEk2Mode: (Ek2Mode) -> Unit,
    val onSetEk2Target: (Ek2Target) -> Unit,
    val onSetEk2PulseX10: (Int) -> Unit,
    val onSetEk2SweepSpeed: (Int) -> Unit,
    val onSetD9SafeClamp: (Boolean) -> Unit,
    val onClearEventLog: () -> Unit,
    val buildCsv: () -> String
)

@Composable
private fun ServiceCard(title: String, content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, LocalMausColors.current.outlineHairline)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ButtonRow(content: @Composable () -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) { content() }
}

@Composable
private fun ServiceButton(label: String, onClick: () -> Unit, enabled: Boolean = true, isActive: Boolean = false) {
    val mausColors = LocalMausColors.current
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (isActive) mausColors.warning.copy(alpha = 0.22f) else Color.Transparent,
            contentColor = if (isActive) mausColors.warning else MaterialTheme.colorScheme.onSurface
        ),
        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
    ) { Text(label) }
}

@Composable
private fun EventLogCard(uiState: TankUiState, onClearEventLog: () -> Unit, buildCsv: () -> String) {
    val mausColors = LocalMausColors.current
    val context = LocalContext.current
    var isOpen by remember { mutableStateOf(false) }
    ServiceCard("Eseménynapló (${uiState.eventLog.size})") {
        ButtonRow {
            ServiceButton(if (isOpen) "Elrejtés" else "Megnyitás", { isOpen = !isOpen })
            ServiceButton("CSV megosztása", {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/csv"
                    putExtra(Intent.EXTRA_SUBJECT, "E-100 145 Telemetria")
                    putExtra(Intent.EXTRA_TEXT, buildCsv())
                }
                context.startActivity(Intent.createChooser(intent, "CSV megosztása"))
            })
            ServiceButton("Napló törlése", onClearEventLog)
        }
        if (isOpen) {
            uiState.eventLog.take(10).forEach { event ->
                Text(
                    text = "[${event.timestamp}] ${event.message}",
                    style = TabularTelemetryStyle.copy(fontSize = 11.sp),
                    color = when (event.level) {
                        LogLevel.CRIT -> mausColors.error
                        LogLevel.WARN -> mausColors.warning
                        LogLevel.OK -> mausColors.positive
                        LogLevel.INFO -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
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
