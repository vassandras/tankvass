package hu.maus145.dashboard.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import hu.maus145.dashboard.transport.ConnectionStatus
import hu.maus145.dashboard.transport.PairedBluetoothDevice
import hu.maus145.dashboard.transport.TransportMode
import hu.maus145.dashboard.ui.TankUiState
import hu.maus145.dashboard.ui.theme.LocalMausColors
import hu.maus145.dashboard.ui.theme.TabularTelemetryStyle

@Composable
fun BluetoothDeviceDialog(
    uiState: TankUiState,
    onRefreshDevices: () -> Unit,
    onConnectDevice: (String) -> Unit,
    onDisconnect: () -> Unit,
    onSwitchToSimulator: () -> Unit,
    onDismiss: () -> Unit
) {
    val mausColors = LocalMausColors.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("HC-05 Bluetooth SPP & Szimulátor") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Aktív mód: ${if (uiState.transportMode == TransportMode.SIMULATOR) "SZIMULÁTOR (60 FPS)" else uiState.health.deviceLabel}",
                    style = TabularTelemetryStyle,
                    color = mausColors.steelCyan
                )

                if (uiState.health.lastError != null) {
                    Text(
                        text = uiState.health.lastError,
                        style = MaterialTheme.typography.bodySmall,
                        color = mausColors.error
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onRefreshDevices,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) { Text("Lista frissítése") }

                    if (uiState.transportMode == TransportMode.HC05_LIVE &&
                        uiState.health.status == ConnectionStatus.CONNECTED
                    ) {
                        OutlinedButton(
                            onClick = onDisconnect,
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) { Text("Bontás") }
                    }
                }

                if (uiState.pairedDevices.isEmpty()) {
                    Text(
                        text = "Nincs listázott párosított eszköz. Párosítsd a HC-05 modult az Android Bluetooth beállításaiban (PIN: 1234 / 0000), majd nyomd meg a Frissítést.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    val prioritized = uiState.pairedDevices.sortedByDescending { dev ->
                        when {
                            dev.address == uiState.settings.lastHc05Address -> 2
                            dev.name.contains("HC-05", ignoreCase = true) || dev.name.contains("HC05", ignoreCase = true) -> 1
                            else -> 0
                        }
                    }
                    val quickTarget = prioritized.firstOrNull {
                        it.address == uiState.settings.lastHc05Address ||
                            it.name.contains("HC-05", ignoreCase = true) ||
                            it.name.contains("HC05", ignoreCase = true)
                    }
                    if (quickTarget != null && uiState.health.status != ConnectionStatus.CONNECTED) {
                        Button(
                            onClick = {
                                onConnectDevice(quickTarget.address)
                                onDismiss()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = mausColors.petrol),
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text("Gyors csatlakozás: ${quickTarget.name}")
                        }
                    }
                    prioritized.forEach { dev: PairedBluetoothDevice ->
                        val isLast = dev.address == uiState.settings.lastHc05Address
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.background,
                            border = BorderStroke(
                                1.dp,
                                if (isLast) mausColors.steelCyan else mausColors.outlineHairline
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onConnectDevice(dev.address)
                                    onDismiss()
                                }
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(dev.name, fontWeight = FontWeight.SemiBold)
                                Text(dev.address, style = TabularTelemetryStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSwitchToSimulator()
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = mausColors.petrol),
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text("Szimulátor mód")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) { Text("Bezárás") }
        }
    )
}
