package hu.maus145.dashboard.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hu.maus145.dashboard.domain.VminAlarmLevel
import hu.maus145.dashboard.protocol.StopReason
import hu.maus145.dashboard.protocol.TelemetrySnapshot
import hu.maus145.dashboard.transport.ConnectionStatus
import hu.maus145.dashboard.transport.TransportMode
import hu.maus145.dashboard.ui.TankUiState
import hu.maus145.dashboard.ui.components.TankScene
import hu.maus145.dashboard.ui.components.TankSceneMode
import hu.maus145.dashboard.ui.components.rememberTankSceneState
import hu.maus145.dashboard.ui.theme.LocalMausColors
import hu.maus145.dashboard.ui.theme.TabularTelemetryStyle
import java.util.Locale
import kotlin.math.roundToInt

private val STAGE_HEIGHT = 392.dp
private val PILL_WIDTH = 94.dp
private val PILL_HEIGHT = 48.dp
private val PILL_MARGIN = 10.dp
private val HU: Locale = Locale.forLanguageTag("hu-HU")

/** A robbantott ábra egy megnevezett része; az `id` a térbeli modell azonosítója. */
private enum class TankPart(val id: String, val label: String, val onLeft: Boolean, val top: Dp) {
    TURRET("turret", "Torony", true, 14.dp),
    LEFT("left", "Bal motor", true, 196.dp),
    RIGHT("right", "Jobb motor", true, 254.dp),
    CONTROLLER("esp", "Vezérlő", true, 312.dp),
    BATTERY("battery", "Akku", false, 196.dp),
    SOUND("sound", "Hang", false, 254.dp)
}

private enum class Tone { GOOD, WARN, BAD, UNKNOWN }

private data class PartInfo(
    val title: String,
    val state: String,
    val tone: Tone,
    val live: String,
    val rows: List<Pair<String, String>>
)

/** 1. Áttekintés: robbantott, forgatható E-100 élő adatokkal. */
@Composable
fun HomeScreen(uiState: TankUiState, onStartDriving: () -> Unit, onOpenWiring: () -> Unit, modifier: Modifier = Modifier) {
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = TankPart.entries.firstOrNull { it.id == selectedId }

    val card: @Composable () -> Unit = {
        InfoCard(selected?.let { partInfo(it, uiState) } ?: wholeTankInfo(uiState))
        if (!uiState.isEstopActive) {
            val mausColors = LocalMausColors.current
            Button(
                onClick = onStartDriving,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = mausColors.accent, contentColor = mausColors.onAccent),
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) { Text("Vezetés indítása", fontSize = 16.sp) }
        }
    }

    BoxWithConstraints(modifier) {
        if (maxWidth >= 700.dp) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                ExplodedStage(uiState, selected, { selectedId = it?.id }, onOpenWiring, Modifier.weight(1.2f))
                Column(Modifier.weight(1f).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) { card() }
            }
        } else {
            Column {
                ExplodedStage(uiState, selected, { selectedId = it?.id }, onOpenWiring, Modifier.fillMaxWidth())
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) { card() }
            }
        }
    }
}

@Composable
private fun ExplodedStage(
    uiState: TankUiState,
    selected: TankPart?,
    onSelect: (TankPart?) -> Unit,
    onOpenWiring: () -> Unit,
    modifier: Modifier = Modifier
) {
    val mausColors = LocalMausColors.current
    val density = LocalDensity.current
    val scene = rememberTankSceneState(TankSceneMode.EXPLODED)
    var exploded by rememberSaveable { mutableStateOf(true) }

    LaunchedEffect(scene.isReady, exploded) { scene.explode(exploded) }
    LaunchedEffect(scene.isReady, selected) { scene.select(selected?.id) }

    Box(
        modifier
            .height(STAGE_HEIGHT)
            .background(Brush.radialGradient(listOf(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.background)))
    ) {
        TankScene(scene, Modifier.fillMaxSize())
        Box(
            Modifier
                .fillMaxSize()
                .draggable(
                    state = rememberDraggableState { deltaPx -> scene.turn(with(density) { deltaPx.toDp().value } * 0.01f) },
                    orientation = Orientation.Horizontal
                )
                .semantics { contentDescription = "Az E-100 robbantott ábrája, húzással forgatható" }
        )

        if (exploded && scene.isReady) {
            Canvas(Modifier.fillMaxSize()) {
                for (part in TankPart.entries) {
                    val anchor = scene.anchors[part.id] ?: continue
                    val pillEdge = (PILL_MARGIN + PILL_WIDTH).toPx()
                    val from = Offset(if (part.onLeft) pillEdge else size.width - pillEdge, (part.top + PILL_HEIGHT / 2).toPx())
                    val to = Offset(anchor.x.toPx(), anchor.y.toPx())
                    drawLine(mausColors.accent, from, to, strokeWidth = 1.5.dp.toPx(), alpha = 0.9f)
                    drawCircle(mausColors.accent, radius = 3.5.dp.toPx(), center = to)
                }
            }
        }

        for (part in TankPart.entries) {
            PartPill(
                label = part.label,
                info = partInfo(part, uiState),
                isSelected = part == selected,
                onClick = { onSelect(if (part == selected) null else part) },
                modifier = Modifier
                    .align(if (part.onLeft) Alignment.TopStart else Alignment.TopEnd)
                    .offset(x = if (part.onLeft) PILL_MARGIN else -PILL_MARGIN, y = part.top)
            )
        }

        Column(
            modifier = Modifier.align(Alignment.TopEnd).offset(x = -PILL_MARGIN, y = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.End
        ) {
            StageButton(if (exploded) "Összerakás" else "Szétszedés") { exploded = !exploded }
            StageButton("Bekötési rajz", onOpenWiring)
        }

        if (scene.failure == null) {
            Text(
                text = "Húzd el a forgatáshoz, koppints egy részre",
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 8.dp),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun StageButton(label: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        colors = ButtonDefaults.buttonColors(containerColor = LocalMausColors.current.petrol, contentColor = Color.White),
        contentPadding = PaddingValues(horizontal = 14.dp),
        modifier = Modifier.height(48.dp)
    ) { Text(label) }
}

@Composable
private fun PartPill(label: String, info: PartInfo, isSelected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val mausColors = LocalMausColors.current
    Surface(
        onClick = onClick,
        modifier = modifier.size(PILL_WIDTH, PILL_HEIGHT).semantics { selected = isSelected },
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, if (isSelected) mausColors.accent else MaterialTheme.colorScheme.outline)
    ) {
        Column(Modifier.padding(horizontal = 8.dp), verticalArrangement = Arrangement.Center) {
            Text(label, maxLines = 1, style = MaterialTheme.typography.labelMedium, lineHeight = 15.sp)
            Text(
                text = info.live,
                maxLines = 1,
                style = TabularTelemetryStyle.copy(fontSize = 14.sp),
                color = if (info.tone == Tone.GOOD) mausColors.accent else toneColor(info.tone)
            )
        }
    }
}

@Composable
private fun InfoCard(info: PartInfo) {
    val mausColors = LocalMausColors.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, mausColors.outlineHairline)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(info.title, Modifier.weight(1f).alignByBaseline(), style = MaterialTheme.typography.titleMedium)
                Text(info.state, Modifier.alignByBaseline(), style = MaterialTheme.typography.labelLarge, color = toneColor(info.tone))
            }
            info.rows.forEach { (name, value) ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        name,
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(value, style = TabularTelemetryStyle.copy(fontSize = 15.sp))
                }
            }
        }
    }
}

@Composable
private fun toneColor(tone: Tone): Color {
    val mausColors = LocalMausColors.current
    return when (tone) {
        Tone.GOOD -> mausColors.positive
        Tone.WARN -> mausColors.warning
        Tone.BAD -> mausColors.error
        Tone.UNKNOWN -> MaterialTheme.colorScheme.onSurfaceVariant
    }
}

private fun wholeTankInfo(uiState: TankUiState): PartInfo {
    val isKilled = uiState.virtualCh3KillActive || uiState.telemetry.ch3Us < 1200
    val (state, tone) = when {
        uiState.isEstopActive -> "Leállítva" to Tone.BAD
        !isLinkUp(uiState) -> "Nincs kapcsolat" to Tone.BAD
        isKilled -> "A Futaba leállította" to Tone.BAD
        uiState.telemetry.driveOn == false -> "Hajtás kikapcsolva" to Tone.WARN
        uiState.transportMode == TransportMode.SIMULATOR -> "Szimulátor" to Tone.WARN
        else -> "Csatlakozva" to Tone.GOOD
    }
    return PartInfo(
        title = "A tank állapota",
        state = state,
        tone = tone,
        live = "",
        rows = listOf(
            "Végsebesség plafonja" to "${uiState.settings.activeTuning.maxSpeedPct}%",
            "Legmelegebb hajtás" to reading(uiState.telemetry.driveTempC, "%.0f °C"),
            "Futaba leállító (CH3)" to if (isKilled) "leállít" else "kész"
        )
    )
}

private fun partInfo(part: TankPart, uiState: TankUiState): PartInfo {
    val telemetry = uiState.telemetry
    if (!isLinkUp(uiState)) return PartInfo(part.label, "Nincs kapcsolat", Tone.UNKNOWN, "–", emptyList())
    return when (part) {
        TankPart.TURRET -> PartInfo(
            title = "Torony",
            state = if (telemetry.turretDeg == null) "Nincs adat" else if (telemetry.turretDeg.roundToInt() == 0) "Középen" else "Elfordítva",
            tone = if (telemetry.turretDeg == null) Tone.UNKNOWN else Tone.GOOD,
            live = degrees(telemetry.turretDeg),
            rows = listOf("Elfordulás" to degrees(telemetry.turretDeg), "Löveg emelése" to degrees(telemetry.gunDeg))
        )
        TankPart.LEFT -> motorInfo("Bal motor", telemetry.leftAmps, telemetry)
        TankPart.RIGHT -> motorInfo("Jobb motor", telemetry.rightAmps, telemetry)
        TankPart.CONTROLLER -> PartInfo(
            title = "Vezérlő",
            state = if (uiState.isEstopActive) "Leállítva" else "Fut",
            tone = if (uiState.isEstopActive) Tone.BAD else Tone.GOOD,
            live = "${telemetry.mcuTempC} °C",
            rows = listOf(
                "Kapcsolat" to if (uiState.transportMode == TransportMode.SIMULATOR) "szimulátor" else "HC-05",
                "Futaba-jel" to "${telemetry.rxHz} Hz",
                "Chip hőmérséklete" to "${telemetry.mcuTempC} °C"
            )
        )
        TankPart.BATTERY -> batteryInfo(uiState)
        TankPart.SOUND -> PartInfo(
            title = "Hang",
            state = "Kézi indítás",
            tone = Tone.GOOD,
            live = "${telemetry.benediniPos}. hang",
            rows = listOf("Utoljára kiválasztva" to "${telemetry.benediniPos}. hang")
        )
    }
}

private fun motorInfo(title: String, amps: Float?, telemetry: TelemetrySnapshot): PartInfo {
    val (state, tone) = when {
        telemetry.stopReason == StopReason.OVERCURRENT -> "Túláram miatt állt le" to Tone.BAD
        telemetry.stopReason == StopReason.OVERHEAT -> "Melegedés miatt állt le" to Tone.BAD
        telemetry.driveOn == false -> "Hajtás kikapcsolva" to Tone.UNKNOWN
        amps == null -> "Nincs adat" to Tone.UNKNOWN
        else -> "Rendben" to Tone.GOOD
    }
    return PartInfo(
        title = title,
        state = state,
        tone = tone,
        live = reading(amps, "%.1f A"),
        rows = listOf("Áram" to reading(amps, "%.1f A"), "Legmelegebb hajtás" to reading(telemetry.driveTempC, "%.0f °C"))
    )
}

private fun batteryInfo(uiState: TankUiState): PartInfo {
    val chemistry = uiState.settings.batteryChemistry
    val shown = reading(uiState.calibratedVbat.takeIf { it > 0f }, "%.1f V")
    val (state, tone) = when (uiState.vminAlarm) {
        VminAlarmLevel.OK -> "Rendben" to Tone.GOOD
        VminAlarmLevel.WARNING -> "Merül" to Tone.WARN
        VminAlarmLevel.CRITICAL -> "Lemerült" to Tone.BAD
        VminAlarmLevel.WRONG_BATTERY -> "Rossz akkutípus" to Tone.WARN
        VminAlarmLevel.NO_DATA -> "Nincs adat" to Tone.UNKNOWN
    }
    return PartInfo(
        title = "Akku, ${chemistry.displayName}",
        state = state,
        tone = tone,
        live = shown,
        rows = listOf(
            "Feszültség" to shown,
            "Riasztás" to String.format(HU, "%.1f V / %.1f V", chemistry.warnVolts, chemistry.critVolts),
            "Eddigi legkisebb" to reading(uiState.calibratedVmin.takeIf { it > 0f }, "%.1f V"),
            "Hajtás" to when (uiState.telemetry.driveOn) {
                true -> "bekapcsolva"
                false -> "kikapcsolva"
                null -> "–"
            }
        )
    )
}

private fun isLinkUp(uiState: TankUiState) =
    uiState.transportMode == TransportMode.SIMULATOR || uiState.health.status == ConnectionStatus.CONNECTED

/** Szenzor nélkül nincs szám, mert az egészségesnek látszana. */
private fun reading(value: Float?, format: String): String = if (value == null) "–" else String.format(HU, format, value)

private fun degrees(value: Float?): String = if (value == null) "–" else "${value.roundToInt()}°"
