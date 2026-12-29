package hu.maus145.dashboard.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hu.maus145.dashboard.domain.BOARD_PINS
import hu.maus145.dashboard.domain.LinkKind
import hu.maus145.dashboard.domain.PowerUpStep
import hu.maus145.dashboard.domain.WiringLink
import hu.maus145.dashboard.domain.WiringPart
import hu.maus145.dashboard.domain.WiringState
import hu.maus145.dashboard.domain.WiringStatus
import hu.maus145.dashboard.domain.measuredStep
import hu.maus145.dashboard.domain.wiringStatus
import hu.maus145.dashboard.protocol.TelemetrySnapshot
import hu.maus145.dashboard.transport.ConnectionStatus
import hu.maus145.dashboard.transport.TransportMode
import hu.maus145.dashboard.ui.TankUiState
import hu.maus145.dashboard.ui.theme.LocalMausColors
import hu.maus145.dashboard.ui.theme.MausIcons
import hu.maus145.dashboard.ui.theme.TabularTelemetryStyle

private val NODE_HEIGHT = 66.dp
private val ROW_GAP = 26.dp
private val COLUMN_GAP = 10.dp
private const val COLUMNS = 4

/** Bekötési rajz az akkutól a motorokig, élő állapottal és az első bekapcsolás listájával. */
@Composable
fun WiringScreen(uiState: TankUiState, onToggleStep: (String) -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    BackHandler(onBack = onClose)
    var selected by rememberSaveable { mutableStateOf<WiringPart?>(null) }
    val detailsRequester = remember { BringIntoViewRequester() }
    LaunchedEffect(selected) { if (selected != null) detailsRequester.bringIntoView() }
    val isSimulator = uiState.transportMode == TransportMode.SIMULATOR
    val telemetry = uiState.telemetry.takeIf { isSimulator || uiState.health.status == ConnectionStatus.CONNECTED }
    val statuses = WiringPart.entries.associateWith { wiringStatus(it, telemetry, uiState.calibratedVbat, uiState.vminAlarm) }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) { Icon(MausIcons.Back, contentDescription = "Vissza") }
            Text("Bekötési rajz", style = MaterialTheme.typography.titleLarge)
        }
        Notice(
            if (isSimulator) "Terv, hardveren még nincs kimérve. Az állapotok most a szimulátorból jönnek."
            else "Terv, hardveren még nincs kimérve."
        )
        WiringDiagram(statuses, selected, onSelect = { selected = if (it == selected) null else it })
        Text(
            "Folytonos vonal: táp. Szaggatott: jel. Koppints egy elemre a részletekért.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        selected?.let { PartDetails(it, statuses.getValue(it), Modifier.bringIntoViewRequester(detailsRequester)) }
        PowerUpList(uiState.settings.wiringChecklistDone, telemetry, onToggleStep)
        PinTable()
    }
}

@Composable
private fun Notice(text: String) {
    val mausColors = LocalMausColors.current
    Surface(shape = RoundedCornerShape(8.dp), color = mausColors.warning.copy(alpha = 0.16f)) {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.Warning, contentDescription = null, tint = mausColors.warning, modifier = Modifier.size(20.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun WiringDiagram(statuses: Map<WiringPart, WiringStatus>, selected: WiringPart?, onSelect: (WiringPart) -> Unit) {
    val liveColor = LocalMausColors.current.accent
    val idleColor = MaterialTheme.colorScheme.outline
    val signalColor = MaterialTheme.colorScheme.onSurfaceVariant
    val rows = WiringPart.entries.maxOf { it.row } + 1

    BoxWithConstraints(Modifier.widthIn(max = 600.dp).fillMaxWidth().height(NODE_HEIGHT * rows + ROW_GAP * (rows - 1))) {
        val columnWidth = (maxWidth - COLUMN_GAP * (COLUMNS - 1)) / COLUMNS
        Canvas(Modifier.matchParentSize()) {
            // A nem élő vonal alul, hogy az élő mindig látszódjon
            for (link in WiringPart.LINKS.sortedBy { it.isLive(statuses.getValue(it.from).state) }) {
                val isLive = link.isLive(statuses.getValue(link.from).state)
                drawLink(link, columnWidth, if (link.kind == LinkKind.SIGNAL) signalColor else if (isLive) liveColor else idleColor, if (isLive) 3.dp else 1.5.dp)
            }
        }
        for (part in WiringPart.entries) {
            WiringNode(
                part = part,
                status = statuses.getValue(part),
                isSelected = part == selected,
                onClick = { onSelect(part) },
                modifier = Modifier
                    .offset(x = (columnWidth + COLUMN_GAP) * part.columns.first, y = (NODE_HEIGHT + ROW_GAP) * part.row)
                    .size(columnWidth * part.columns.count() + COLUMN_GAP * (part.columns.count() - 1), NODE_HEIGHT)
            )
        }
    }
}

private fun DrawScope.nodeRect(part: WiringPart, columnWidth: Dp): Rect {
    val step = (columnWidth + COLUMN_GAP).toPx()
    val left = step * part.columns.first
    val top = (NODE_HEIGHT + ROW_GAP).toPx() * part.row
    return Rect(left, top, left + step * part.columns.count() - COLUMN_GAP.toPx(), top + NODE_HEIGHT.toPx())
}

/** Egymás feletti elemek közt függőleges vonal, különben a sorok és oszlopok közti résben kanyarodik. */
private fun DrawScope.drawLink(link: WiringLink, columnWidth: Dp, color: Color, width: Dp) {
    val from = nodeRect(link.from, columnWidth)
    val to = nodeRect(link.to, columnWidth)
    val overlapLeft = maxOf(from.left, to.left)
    val overlapRight = minOf(from.right, to.right)
    val path = Path()
    if (overlapLeft < overlapRight) {
        val x = (overlapLeft + overlapRight) / 2
        path.moveTo(x, if (to.top > from.top) from.bottom else from.top)
        path.lineTo(x, if (to.top > from.top) to.top else to.bottom)
    } else if (link.kind == LinkKind.SIGNAL) {
        val gapY = from.bottom + ROW_GAP.toPx() / 2
        val entry = Offset(to.left + to.width / 4, to.top)
        path.moveTo(from.right - from.width / 4, from.bottom)
        path.lineTo(from.right - from.width / 4, gapY)
        path.lineTo(entry.x, gapY)
        path.lineTo(entry.x, entry.y)
    } else {
        val gutterX = from.left - COLUMN_GAP.toPx() / 2
        path.moveTo(from.left, from.center.y)
        path.lineTo(gutterX, from.center.y)
        path.lineTo(gutterX, to.center.y)
        path.lineTo(to.right, to.center.y)
    }
    val dash = if (link.kind == LinkKind.SIGNAL) PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())) else null
    drawPath(path, color, style = Stroke(width.toPx(), pathEffect = dash))
}

@Composable
private fun WiringNode(part: WiringPart, status: WiringStatus, isSelected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val color = stateColor(status.state)
    Surface(
        onClick = onClick,
        modifier = modifier.semantics { selected = isSelected },
        shape = RoundedCornerShape(8.dp),
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(if (status.state == WiringState.ALARM) 2.dp else 1.dp, if (status.state == WiringState.NO_DATA) MaterialTheme.colorScheme.outline else color)
    ) {
        Column(Modifier.padding(horizontal = 6.dp, vertical = 4.dp), verticalArrangement = Arrangement.Center) {
            Text(part.label, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                StateIcon(status.state, if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else color)
                Text(
                    text = status.reading ?: status.state.label,
                    maxLines = 1,
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else color
                )
            }
        }
    }
}

/** Az állapotot az ikon is mutatja, nem csak a szín. Adat nélkül nincs ikon. */
@Composable
private fun StateIcon(state: WiringState, tint: Color) {
    val icon = when (state) {
        WiringState.POWERED -> MausIcons.Bolt
        WiringState.OFF -> MausIcons.Power
        WiringState.ALARM -> Icons.Filled.Warning
        WiringState.NO_DATA -> return
    }
    Icon(icon, contentDescription = state.label, tint = tint, modifier = Modifier.size(13.dp))
}

@Composable
private fun stateColor(state: WiringState): Color = when (state) {
    WiringState.POWERED -> LocalMausColors.current.positive
    WiringState.ALARM -> LocalMausColors.current.error
    WiringState.OFF, WiringState.NO_DATA -> MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable
private fun WiringCard(title: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, LocalMausColors.current.outlineHairline)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun PartDetails(part: WiringPart, status: WiringStatus, modifier: Modifier) = WiringCard(part.label, modifier) {
    DetailRow("Állapot", listOfNotNull(status.state.label, status.reading).joinToString(", "))
    part.details.forEach { (name, value) -> DetailRow(name, value) }
}

@Composable
private fun DetailRow(name: String, value: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(name, Modifier.width(96.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun PowerUpList(done: Set<String>, telemetry: TelemetrySnapshot?, onToggle: (String) -> Unit) = WiringCard("Első bekapcsolás") {
    Text("A pipát te teszed be, a szenzorjeles sorokat az app méri.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    for (step in PowerUpStep.entries) {
        if (step.isMeasured) MeasuredStep(step, measuredStep(step, telemetry)) else {
            Row(
                Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .toggleable(step.id in done, role = Role.Checkbox, onValueChange = { onToggle(step.id) }),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Checkbox(checked = step.id in done, onCheckedChange = null, modifier = Modifier.size(24.dp))
                Text(step.text, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
    Text(
        "Kikapcsoláskor előbb a hajtás, utána a logika, végül húzd le az akkut. A bekapcsolva felejtett logika tönkreteszi.",
        style = MaterialTheme.typography.bodyMedium
    )
}

@Composable
private fun MeasuredStep(step: PowerUpStep, result: Boolean?) {
    val mausColors = LocalMausColors.current
    val (text, color) = when (result) {
        true -> "rendben" to mausColors.positive
        false -> "még nem" to mausColors.warning
        null -> "nincs adat" to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(Icons.Filled.Sensors, contentDescription = "Mért adat", tint = color, modifier = Modifier.size(24.dp))
        Text(step.text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(text, style = MaterialTheme.typography.labelLarge, color = color)
    }
}

@Composable
private fun PinTable() = WiringCard("ESP32 lábak") {
    BOARD_PINS.filter { it.firmwareName != null }.forEach { PinRow(it.gpio, it.use) }
    Text(
        "Tervezett lábak, a firmware még nem használja őket:",
        Modifier.padding(top = 6.dp),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    BOARD_PINS.filter { it.firmwareName == null }.forEach { PinRow(it.gpio, it.use) }
}

@Composable
private fun PinRow(gpio: Int, use: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("GPIO$gpio", Modifier.width(68.dp), style = TabularTelemetryStyle)
        Text(use, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
    }
}
