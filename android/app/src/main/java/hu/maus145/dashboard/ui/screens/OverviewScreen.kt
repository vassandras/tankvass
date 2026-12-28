package hu.maus145.dashboard.ui.screens

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hu.maus145.dashboard.R
import hu.maus145.dashboard.domain.VminAlarmLevel
import hu.maus145.dashboard.ui.LogLevel
import hu.maus145.dashboard.ui.TankUiState
import hu.maus145.dashboard.ui.components.ArcGauge
import hu.maus145.dashboard.ui.theme.LocalMausColors
import hu.maus145.dashboard.ui.theme.TabularTelemetryStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 1. Áttekintés — Tiszta hardverstátusz, E-100 „145” robbantott ábra és modul-diagnosztika.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OverviewScreen(
    uiState: TankUiState,
    isLandscape: Boolean = false,
    onResetVmin: () -> Unit,
    onOpenWiringGuide: () -> Unit,
    onClearEventLog: () -> Unit,
    buildCsv: () -> String,
    modifier: Modifier = Modifier
) {
    val mausColors = LocalMausColors.current
    val context = LocalContext.current
    val hu = Locale.forLanguageTag("hu-HU")
    val telemetry = uiState.telemetry
    val tuning = uiState.settings.activeTuning
    var showLog by remember { mutableStateOf(false) }

    val statusCard: @Composable () -> Unit = {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, mausColors.outlineHairline)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "E-100 „145” — Rendszerstátusz",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "1:6 • Hajtásakku: ${uiState.settings.batteryChemistry.displayName} • Vezérlőakku: 3S",
                            style = TabularTelemetryStyle.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (uiState.isEstopActive) mausColors.error else mausColors.positive.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = if (uiState.isEstopActive) "VÉSZSTOP" else "ÜZEMKÉSZ",
                            style = TabularTelemetryStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                            color = if (uiState.isEstopActive) Color.White else mausColors.positive,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                val voltageOk = uiState.vminAlarm == VminAlarmLevel.OK
                val rxOk = telemetry.failSafeCount == 0
                val logicOk = uiState.logicAlarm == VminAlarmLevel.OK

                // B irány: Spatial Cutaway HUD — a robbantott E-100 3 rétegéhez igazított lebegő státusz-jelzők
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (isLandscape) 210.dp else 245.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.e100_exploded),
                        contentDescription = "E-100 145 robbantott műszaki ábra",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().padding(vertical = 10.dp)
                    )

                    SubsystemPill(
                        label = "Torony D9: 1400–1600 µs",
                        color = mausColors.steelCyan,
                        modifier = Modifier.align(Alignment.TopStart).padding(6.dp)
                    )
                    SubsystemPill(
                        label = "Vezérlőakku: ${formatReading(telemetry.logicVolts)} V • ${telemetry.mcuTempC}°C",
                        color = if (logicOk) mausColors.positive else mausColors.error,
                        modifier = Modifier.align(Alignment.CenterEnd).padding(6.dp)
                    )
                    SubsystemPill(
                        label = "R617FS ${telemetry.rxHz} Hz • TBS5",
                        color = if (rxOk) mausColors.positive else mausColors.warning,
                        modifier = Modifier.align(Alignment.BottomStart).padding(6.dp)
                    )
                    SubsystemPill(
                        label = "Hajtás",
                        color = if (voltageOk) mausColors.positive else mausColors.error,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp)
                    )
                }
            }
        }
    }

    val telemetryAndLogColumn: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val voltColor = when (uiState.vminAlarm) {
                VminAlarmLevel.OK -> mausColors.positive
                VminAlarmLevel.WARNING, VminAlarmLevel.WRONG_BATTERY, VminAlarmLevel.NO_DATA -> mausColors.warning
                VminAlarmLevel.CRITICAL -> mausColors.error
            }
            val voltFraction = (uiState.batteryPercent / 100f).coerceIn(0f, 1f)
            val drivePct = ((abs(telemetry.d6Us - 1500) + abs(telemetry.d7Us - 1500)) / 10f)
                .roundToInt()
                .coerceIn(0, 100)
            val estRpm = (36000f * (drivePct / 100f) * (uiState.calibratedVbat / 12.0f)).roundToInt()
            val deltaV = (uiState.calibratedVbat - uiState.calibratedVmin).coerceAtLeast(0f)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ArcGauge(
                    label = "AKKU",
                    valueText = String.format(hu, "%.1f V", uiState.calibratedVbat),
                    subText = "VMIN ${String.format(hu, "%.1f V", uiState.calibratedVmin)}",
                    fraction = voltFraction,
                    accentColor = voltColor,
                    modifier = Modifier.weight(1f)
                )
                ArcGauge(
                    label = "HAJTÁS",
                    valueText = "$drivePct%",
                    subText = "~$estRpm RPM • ΔV ${String.format(hu, "%.1fV", deltaV)}",
                    fraction = drivePct / 100f,
                    accentColor = mausColors.steelCyan,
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
                        Text(
                            text = "D6: ${telemetry.d6Us} µs • D7: ${telemetry.d7Us} µs • D9: ${uiState.d9Us} µs",
                            style = TabularTelemetryStyle.copy(fontSize = 12.sp),
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        )
                        Text(
                            text = "FS: ${telemetry.failSafeCount}",
                            style = TabularTelemetryStyle.copy(fontSize = 12.sp),
                            maxLines = 1,
                            softWrap = false,
                            color = if (telemetry.failSafeCount > 0) mausColors.warning else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Text(
                        text = "Áram B/J: ${formatReading(telemetry.leftAmps)} / ${formatReading(telemetry.rightAmps)} A" +
                            " • Hajtás hő: ${formatReading(telemetry.driveTempC)} °C",
                        style = TabularTelemetryStyle.copy(fontSize = 12.sp)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onResetVmin,
                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)
                        ) { Text("VMIN Reset") }
                        OutlinedButton(
                            onClick = onOpenWiringGuide,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = mausColors.steelCyan),
                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)
                        ) {
                            Icon(Icons.Default.Cable, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                            Text("Kapcsolási rajz")
                        }
                    }
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, mausColors.outlineHairline)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clickable { showLog = !showLog },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Eseménynapló (${uiState.eventLog.size})",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    val csv = buildCsv()
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/csv"
                                        putExtra(Intent.EXTRA_SUBJECT, "E-100 145 Telemetria")
                                        putExtra(Intent.EXTRA_TEXT, csv)
                                    }
                                    context.startActivity(Intent.createChooser(intent, "CSV megosztása"))
                                },
                                modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            ) { Icon(Icons.Default.Share, contentDescription = "CSV megosztása") }
                            IconButton(
                                onClick = onClearEventLog,
                                modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            ) { Icon(Icons.Default.DeleteSweep, contentDescription = "Napló törlése") }
                            Icon(
                                imageVector = if (showLog) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = null,
                                tint = mausColors.steelCyan
                            )
                        }
                    }
                    AnimatedVisibility(visible = showLog) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            uiState.eventLog.take(10).forEach { ev ->
                                val evColor = when (ev.level) {
                                    LogLevel.CRIT -> mausColors.error
                                    LogLevel.WARN -> mausColors.warning
                                    LogLevel.OK -> mausColors.positive
                                    LogLevel.INFO -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                                Text(
                                    text = "[${ev.timestamp}] ${ev.message}",
                                    style = TabularTelemetryStyle.copy(fontSize = 11.sp),
                                    color = evColor
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (isLandscape) {
        Row(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) { statusCard() }
            Column(modifier = Modifier.weight(1f)) { telemetryAndLogColumn() }
        }
    } else {
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            statusCard()
            telemetryAndLogColumn()
        }
    }
}

@Composable
private fun SubsystemPill(label: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = Color(0xCC0B0D0E),
        border = BorderStroke(1.dp, color.copy(alpha = 0.65f))
    ) {
        Text(
            text = label,
            style = TabularTelemetryStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
            color = color,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
        )
    }
}

/** Hiányzó szenzornál kötőjel, mert akkor az adott védelem sem működik. */
private fun formatReading(value: Float?): String =
    if (value == null) "–" else String.format(Locale.forLanguageTag("hu-HU"), "%.1f", value)
