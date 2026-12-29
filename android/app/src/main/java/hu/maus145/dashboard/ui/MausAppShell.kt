package hu.maus145.dashboard.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hu.maus145.dashboard.data.DrivingProfileId
import hu.maus145.dashboard.data.TurretHomeMode
import hu.maus145.dashboard.domain.BatteryChemistry
import hu.maus145.dashboard.protocol.TuningFrame
import hu.maus145.dashboard.ui.components.BluetoothDeviceDialog
import hu.maus145.dashboard.ui.components.TopStatusBar
import hu.maus145.dashboard.ui.screens.DriveScreen
import hu.maus145.dashboard.ui.screens.HomeScreen
import hu.maus145.dashboard.ui.screens.ProgrammingScreen
import hu.maus145.dashboard.ui.screens.ServiceActions
import hu.maus145.dashboard.ui.screens.ServicePanel
import hu.maus145.dashboard.ui.screens.SettingsScreen
import hu.maus145.dashboard.ui.screens.SoundTestScreen
import hu.maus145.dashboard.ui.screens.WiringScreen
import hu.maus145.dashboard.ui.theme.MausTheme

@Composable
fun MausAppShell(
    uiState: TankUiState,
    onSelectDestination: (MausDestination) -> Unit,
    onRequestBluetoothPermissions: () -> Unit,
    onRefreshPairedDevices: () -> Unit,
    onConnectHc05: (String) -> Unit,
    onDisconnectHc05: () -> Unit,
    onSwitchToSimulator: () -> Unit,
    onToggleTheme: () -> Unit,
    onTriggerEstop: () -> Unit,
    onReleaseEstop: () -> Unit,
    onDriveStick: (Float, Float) -> Unit,
    onAimStick: (Float, Float) -> Unit,
    onCenterTurret: () -> Unit,
    onApplyProfile: (DrivingProfileId) -> Unit,
    onSaveCustomProfile: () -> Unit,
    onUpdateTuning: (DrivingProfileId, TuningFrame) -> Unit,
    onUpdateBatteryConfig: (BatteryChemistry, Float) -> Unit,
    onUpdateTurretHomeMode: (TurretHomeMode) -> Unit,
    onZeroTurretReference: () -> Unit,
    onTriggerQuickSound: (Int) -> Unit,
    onMgHoldChanged: (Boolean) -> Unit,
    service: ServiceActions,
    onToggleWiringItem: (String) -> Unit,
    onTriggerBenediniSound: (Int) -> Unit,
    onBenediniHoldChanged: (Int, Boolean) -> Unit,
    onClearUartLog: () -> Unit,
    onTeachNeutral: () -> Unit,
    onTeachNextStep: (Int) -> Unit,
    onTeachSkipSound: (Int) -> Unit,
    onTeachReadjustment: () -> Unit,
    onSendProgPulseD12: () -> Unit,
    onRefreshUsbDevices: () -> Unit,
    onFlashFirmware: (Int, String, Int) -> Unit
) {
    var isWiringOpen by rememberSaveable { mutableStateOf(false) }
    var showBluetoothDialog by remember { mutableStateOf(false) }

    val openDestination: (MausDestination) -> Unit = {
        isWiringOpen = false
        onSelectDestination(it)
    }

    if (showBluetoothDialog) {
        BluetoothDeviceDialog(
            uiState = uiState,
            onRefreshDevices = {
                onRequestBluetoothPermissions()
                onRefreshPairedDevices()
            },
            onConnectDevice = onConnectHc05,
            onDisconnect = onDisconnectHc05,
            onSwitchToSimulator = onSwitchToSimulator,
            onDismiss = { showBluetoothDialog = false }
        )
    }

    if (uiState.selectedDestination == MausDestination.DRIVE) {
        // A vezetőnézet világos témában is sötét, hogy a térbeli kép és a kijelzések olvashatók legyenek.
        MausTheme(darkTheme = true) {
            DriveScreen(
                uiState = uiState,
                onExit = { onSelectDestination(MausDestination.OVERVIEW) },
                onDriveStick = onDriveStick,
                onAimStick = onAimStick,
                onCenterTurret = onCenterTurret,
                onFireCannon = { onTriggerQuickSound(3) },
                onMgHoldChanged = onMgHoldChanged,
                onEngineSound = { onTriggerBenediniSound(1) },
                onApplyProfile = onApplyProfile,
                onUpdateTuning = onUpdateTuning,
                onTriggerEstop = onTriggerEstop,
                onReleaseEstop = onReleaseEstop
            )
        }
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isCompactPhone = maxWidth < 600.dp
        val isShortHeight = maxHeight < 500.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopStatusBar(
                    uiState = uiState,
                    onOpenConnection = {
                        onRequestBluetoothPermissions()
                        onRefreshPairedDevices()
                        showBluetoothDialog = true
                    },
                    onToggleTheme = onToggleTheme,
                    onTriggerEstop = onTriggerEstop,
                    onReleaseEstop = onReleaseEstop
                )
            },
            bottomBar = {
                if (isCompactPhone) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp
                    ) {
                        MausDestination.entries.forEach { dest ->
                            NavigationBarItem(
                                selected = uiState.selectedDestination == dest,
                                onClick = { openDestination(dest) },
                                icon = { Icon(dest.icon, contentDescription = dest.title) },
                                label = {
                                    Text(
                                        text = dest.title,
                                        maxLines = 1,
                                        softWrap = false,
                                        fontSize = 12.sp
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (!isCompactPhone) {
                    Surface(
                        color = MaterialTheme.colorScheme.background,
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(if (isShortHeight) 62.dp else 96.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState())
                                .padding(vertical = 6.dp, horizontal = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            MausDestination.entries.forEach { dest ->
                                val selected = uiState.selectedDestination == dest
                                Surface(
                                    onClick = { openDestination(dest) },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(vertical = 6.dp, horizontal = 2.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Icon(
                                            imageVector = dest.icon,
                                            contentDescription = dest.title,
                                            tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (!isShortHeight) {
                                            Text(
                                                text = dest.title,
                                                maxLines = 1,
                                                softWrap = false,
                                                fontSize = 12.sp,
                                                color = if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                val scrollMod = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .verticalScroll(key(uiState.selectedDestination, isWiringOpen) { rememberScrollState() })
                val contentMod = scrollMod.padding(16.dp)

                when (uiState.selectedDestination) {
                    MausDestination.OVERVIEW -> if (isWiringOpen) {
                        WiringScreen(
                            uiState = uiState,
                            onToggleStep = onToggleWiringItem,
                            onClose = { isWiringOpen = false },
                            modifier = contentMod
                        )
                    } else {
                        HomeScreen(
                            uiState = uiState,
                            onStartDriving = { openDestination(MausDestination.DRIVE) },
                            onOpenWiring = { isWiringOpen = true },
                            modifier = scrollMod
                        )
                    }
                    MausDestination.SETTINGS -> SettingsScreen(
                        uiState = uiState,
                        onUpdateTuning = onUpdateTuning,
                        onApplyProfile = onApplyProfile,
                        onSaveCustomProfile = onSaveCustomProfile,
                        onUpdateBatteryConfig = onUpdateBatteryConfig,
                        onUpdateTurretHomeMode = onUpdateTurretHomeMode,
                        onZeroTurretReference = onZeroTurretReference,
                        modifier = contentMod
                    )
                    MausDestination.DRIVE -> Unit // Fent, teljes képernyőn jelenik meg
                    MausDestination.SOUND_TEST -> SoundTestScreen(
                        uiState = uiState,
                        onTriggerSound = onTriggerBenediniSound,
                        onHoldSoundChanged = onBenediniHoldChanged,
                        onClearUartLog = onClearUartLog,
                        modifier = contentMod
                    )
                    MausDestination.PROGRAMMING -> ProgrammingScreen(
                        uiState = uiState,
                        onTeachNeutral = onTeachNeutral,
                        onTeachNextStep = onTeachNextStep,
                        onTeachSkipSound = onTeachSkipSound,
                        onTeachReadjustment = onTeachReadjustment,
                        onSendProgPulseD12 = onSendProgPulseD12,
                        onRefreshUsbDevices = onRefreshUsbDevices,
                        onFlashFirmware = onFlashFirmware,
                        servicePanel = { ServicePanel(uiState, service) },
                        modifier = contentMod
                    )
                }
            }
        }
    }
}
