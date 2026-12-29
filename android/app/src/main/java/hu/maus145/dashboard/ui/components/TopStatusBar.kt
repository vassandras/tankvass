package hu.maus145.dashboard.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hu.maus145.dashboard.domain.TankBattery
import hu.maus145.dashboard.domain.VminAlarmLevel
import hu.maus145.dashboard.transport.ConnectionStatus
import hu.maus145.dashboard.transport.TransportMode
import hu.maus145.dashboard.ui.TankUiState
import hu.maus145.dashboard.ui.theme.LocalMausColors
import java.util.Locale

/** Miért áll a tank; `null`, ha nincs vészstop. A fejléc és a Vezérlés képernyő közös szövege. */
fun stopMessage(uiState: TankUiState): String? = when {
    !uiState.isEstopActive -> null
    uiState.transportMode == TransportMode.HC05_LIVE && uiState.telemetry.estopActive != true ->
        "A vezérlő még nem igazolta vissza a leállást!"
    else -> uiState.telemetry.stopReason?.displayName?.replaceFirstChar { it.uppercase() } ?: "Minden kimenet semlegesben"
}

/** Fejléc: kapcsolat, téma, VÉSZSTOP, alatta a leállás és az akkuriasztás sávja (R01, R05, R11). */
@Composable
fun TopStatusBar(
    uiState: TankUiState,
    onOpenConnection: () -> Unit,
    onToggleTheme: () -> Unit,
    onTriggerEstop: () -> Unit,
    onReleaseEstop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val mausColors = LocalMausColors.current
    val hu = Locale.forLanguageTag("hu-HU")
    val isConnected = uiState.health.status == ConnectionStatus.CONNECTED
    val (linkText, linkColor) = when {
        uiState.transportMode == TransportMode.SIMULATOR -> "Szimulátor, nincs valódi tank" to mausColors.warning
        isConnected && uiState.health.isStaleWarning ->
            "Éles HC-05, késik az adat (${uiState.health.lastPacketAgeMs} ms)" to mausColors.warning
        isConnected -> "Éles HC-05, csatlakozva" to mausColors.positive
        else -> "Éles HC-05, nincs kapcsolat" to mausColors.error
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClickLabel = "Kapcsolat kiválasztása", onClick = onOpenConnection)
                    .defaultMinSize(minHeight = 48.dp),
                verticalArrangement = Arrangement.Center
            ) {
                Text("E-100 „145”", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(8.dp).background(linkColor, CircleShape))
                    Text(
                        text = linkText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            IconButton(onClick = onToggleTheme, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = if (uiState.settings.darkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                    contentDescription = "Téma váltása",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Button(
                onClick = onTriggerEstop,
                colors = ButtonDefaults.buttonColors(containerColor = mausColors.error, contentColor = mausColors.onError),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 18.dp),
                modifier = Modifier.height(48.dp)
            ) {
                Text("VÉSZSTOP", maxLines = 1, softWrap = false, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        HorizontalDivider(color = mausColors.outlineHairline)

        stopMessage(uiState)?.let { reason ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(mausColors.stopSurface)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("A tank leállt", style = MaterialTheme.typography.labelLarge, color = mausColors.onStopSurface)
                    Text(reason, style = MaterialTheme.typography.bodyMedium, color = mausColors.onStopSurface)
                }
                OutlinedButton(
                    onClick = onReleaseEstop,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, mausColors.onStopSurface),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = mausColors.onStopSurface),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) { Text("Feloldás") }
            }
        }

        val (alarmText, alarmColor) = when (uiState.vminAlarm) {
            VminAlarmLevel.CRITICAL ->
                String.format(hu, "Kritikus akkufeszültség: %.1f V (határ: %.1f V)", uiState.calibratedVmin, TankBattery.CRITICAL_VOLTS) to mausColors.error
            VminAlarmLevel.WARNING ->
                String.format(hu, "Merül az akku: %.1f V (határ: %.1f V)", uiState.calibratedVmin, TankBattery.WARN_VOLTS) to mausColors.warning
            VminAlarmLevel.TOO_HIGH ->
                String.format(hu, "Túl magas akkufeszültség: %.1f V. A tank 3S akkura készült.", uiState.calibratedVmin) to mausColors.warning
            VminAlarmLevel.OK, VminAlarmLevel.NO_DATA -> null to mausColors.warning
        }
        val brownoutText = if (uiState.telemetry.brownout) "A vezérlő feszültségesés miatt újraindult. Nyugtázás: Szerviz, VMIN nullázása" else null
        listOfNotNull(alarmText?.let { it to alarmColor }, brownoutText?.let { it to mausColors.error }).forEach { (text, color) ->
            Text(
                text = text,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(color.copy(alpha = 0.16f))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.labelLarge,
                color = color
            )
        }
    }
}
