package hu.maus145.dashboard.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hu.maus145.dashboard.domain.BatteryChemistry
import hu.maus145.dashboard.domain.VminAlarmLevel
import hu.maus145.dashboard.protocol.StopReason
import hu.maus145.dashboard.ui.theme.LocalMausColors
import hu.maus145.dashboard.ui.theme.TabularTelemetryStyle
import java.util.Locale

data class TopBarUiState(
    val isSimulatorMode: Boolean = true,
    val isHc05Connected: Boolean = false,
    val lastPacketAgeMs: Long = 0L,
    val isStaleWarning: Boolean = false,
    val vbatVolts: Float = 12.4f,
    val vminVolts: Float = 11.8f,
    val batteryPercent: Int = 93,
    val vminAlarm: VminAlarmLevel = VminAlarmLevel.OK,
    val batteryChemistry: BatteryChemistry = BatteryChemistry.LIPO_2S,
    val gndOk: Boolean = true,
    val isEstopActive: Boolean = false,
    val isEstopUnconfirmed: Boolean = false,
    val stopReason: StopReason? = null,
    val darkTheme: Boolean = true
)

/**
 * Ultra-vékony 1 soros Tactical AMOLED Cockpit fejléc (R01, R11).
 */
@Composable
fun TopStatusBar(
    state: TopBarUiState,
    isCompactPhone: Boolean,
    onToggleTransportMode: () -> Unit,
    onToggleTheme: () -> Unit,
    onTriggerEstop: () -> Unit,
    onReleaseEstop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val mausColors = LocalMausColors.current
    val hu = Locale.forLanguageTag("hu-HU")

    val (linkLabel, dotColor) = when {
        state.isSimulatorMode -> "SZIM" to mausColors.warning
        state.isHc05Connected && state.isStaleWarning -> "HC-05 (${state.lastPacketAgeMs}ms)" to mausColors.warning
        state.isHc05Connected -> "HC-05" to mausColors.positive
        else -> "HC-05 KI" to mausColors.error
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Bal oldal: állapot-pont + MAUS 145 + élő mini telemetria (kattintható BT választóhoz)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onToggleTransportMode)
                    .padding(vertical = 4.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Bluetooth,
                    contentDescription = "Bluetooth / Szimulátor váltása",
                    tint = dotColor,
                    modifier = Modifier.size(18.dp)
                )
                Column {
                    Text(
                        text = "E-100 „145”",
                        maxLines = 1,
                        softWrap = false,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        )
                    )
                    Text(
                        text = String.format(
                            hu,
                            "%s • %.1f V (%d%%) • GND",
                            linkLabel,
                            state.vbatVolts,
                            state.batteryPercent
                        ),
                        maxLines = 1,
                        softWrap = false,
                        style = TabularTelemetryStyle.copy(fontSize = 11.sp),
                        color = dotColor
                    )
                }
            }

            // Jobb oldal: Téma ikon + éles piros STOP (VÉSZSTOP 1500 µs)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = onToggleTheme,
                    modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                ) {
                    Icon(
                        imageVector = if (state.darkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                        contentDescription = "Téma váltása",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Button(
                    onClick = onTriggerEstop,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = mausColors.error,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(
                        text = if (isCompactPhone) "STOP" else "VÉSZSTOP 1500 µs",
                        maxLines = 1,
                        softWrap = false,
                        style = TabularTelemetryStyle.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    )
                }
            }
        }

        if (state.isEstopActive) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = mausColors.error.copy(alpha = 0.18f),
                border = BorderStroke(1.dp, mausColors.error)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Warning, contentDescription = null, tint = mausColors.error)
                        Text(
                            text = if (state.isEstopUnconfirmed) {
                                "VÉSZSTOP: NINCS VISSZAIGAZOLÁS!"
                            } else if (state.stopReason != null) {
                                "VÉSZSTOP: ${state.stopReason.displayName}"
                            } else {
                                "VÉSZSTOP AKTÍV (1500 µs)"
                            },
                            style = TabularTelemetryStyle.copy(color = Color.White)
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = onReleaseEstop,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = mausColors.petrol,
                            contentColor = Color.White
                        ),
                        modifier = Modifier.defaultMinSize(minHeight = 40.dp)
                    ) {
                        Text("Feloldás", color = Color.White)
                    }
                }
            }
        }

        if (state.vminAlarm == VminAlarmLevel.CRITICAL) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = mausColors.error.copy(alpha = 0.18f),
                border = BorderStroke(1.dp, mausColors.error)
            ) {
                Text(
                    text = String.format(hu, "KRITIKUS VMIN: %.1f V (< %.1f V)!", state.vminVolts, state.batteryChemistry.critVolts),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    style = TabularTelemetryStyle.copy(fontSize = 11.sp, color = mausColors.error)
                )
            }
        } else if (state.vminAlarm == VminAlarmLevel.WARNING || state.vminAlarm == VminAlarmLevel.WRONG_BATTERY) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = mausColors.warning.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, mausColors.warning)
            ) {
                Text(
                    text = if (state.vminAlarm == VminAlarmLevel.WRONG_BATTERY) {
                        "ROSSZ AKKUTÍPUS: ${state.batteryChemistry.displayName} van beállítva!"
                    } else {
                        String.format(hu, "FIGYELEM VMIN: %.1f V (< %.1f V)", state.vminVolts, state.batteryChemistry.warnVolts)
                    },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    style = TabularTelemetryStyle.copy(fontSize = 11.sp, color = mausColors.warning)
                )
            }
        }
    }
}
