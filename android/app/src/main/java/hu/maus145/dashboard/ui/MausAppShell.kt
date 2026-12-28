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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hu.maus145.dashboard.data.DrivingProfileId
import hu.maus145.dashboard.data.TurretHomeMode
import hu.maus145.dashboard.domain.BatteryChemistry
import hu.maus145.dashboard.protocol.Ek2Mode
import hu.maus145.dashboard.protocol.Ek2Target
import hu.maus145.dashboard.protocol.TuningFrame
import hu.maus145.dashboard.transport.ConnectionStatus
import hu.maus145.dashboard.transport.TransportMode
import hu.maus145.dashboard.ui.components.BluetoothDeviceDialog
import hu.maus145.dashboard.ui.components.TopBarUiState
import hu.maus145.dashboard.ui.components.TopStatusBar
import hu.maus145.dashboard.ui.components.WiringGuideSheet
import hu.maus145.dashboard.ui.screens.ControlTestScreen
import hu.maus145.dashboard.ui.screens.OverviewScreen
import hu.maus145.dashboard.ui.screens.ProgrammingScreen
import hu.maus145.dashboard.ui.screens.SettingsScreen
import hu.maus145.dashboard.ui.screens.SoundTestScreen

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
    onVirtualSticksChanged: (Int, Int) -> Unit,
    onApplyProfile: (DrivingProfileId) -> Unit,
    onSaveCustomProfile: () -> Unit,
    onUpdateTuning: (DrivingProfileId, TuningFrame) -> Unit,
    onUpdateBatteryConfig: (BatteryChemistry, Float) -> Unit,
    onUpdateTurretHomeMode: (TurretHomeMode) -> Unit,
    onZeroTurretReference: () -> Unit,
    onTriggerQuickSound: (Int) -> Unit,
    onMgHoldChanged: (Boolean) -> Unit,
    onStartTurretHome: () -> Unit,
    onToggleAutoDrive: (Boolean) -> Unit,
    onStartAutoFire: () -> Unit,
    onStartPreFlight: (Boolean) -> Unit,
    onSimulateVoltageSag: () -> Unit,
    onSimulateFailSafe: () -> Unit,
    onResetVmin: () -> Unit,
    onToggleWiringItem: (String) -> Unit,
    onClearEventLog: () -> Unit,
    buildCsv: () -> String,
    onSetEk2Mode: (Ek2Mode) -> Unit,
    onSetEk2Target: (Ek2Target) -> Unit,
    onSetEk2PulseX10: (Int) -> Unit,
    onSetEk2SweepSpeed: (Int) -> Unit,
    onSetD9SafeClamp: (Boolean) -> Unit,
    onTriggerBenediniSound: (Int) -> Unit,
    onBenediniHoldChanged: (Int, Boolean) -> Unit,
    onClearUartLog: () -> Unit,
    onTeachNeutral: () -> Unit,
    onTeachNextStep: (Int) -> Unit,
    onTeachSkipSound: (Int) -> Unit,
    onTeachReadjustment: () -> Unit,
    onSendProgPulseD12: () -> Unit,
    onRefreshUsbDevices: () -> Unit,
    onFlashFirmware: (Int, String, Int) -> Unit,
    onTurretHoldChanged: (Int) -> Unit,
    onToggleCh3KillSwitch: () -> Unit,
    onToggleLogicBatteryLow: () -> Unit,
    onToggleSimAudioMute: () -> Unit
) {
    var showWiringSheet by remember { mutableStateOf(false) }
    var showBluetoothDialog by remember { mutableStateOf(false) }

    if (showWiringSheet) {
        WiringGuideSheet(
            checkedIds = uiState.settings.wiringChecklistDone,
            onToggleCheck = onToggleWiringItem,
            onDismiss = { showWiringSheet = false }
        )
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

    val topBarState = TopBarUiState(
        isSimulatorMode = uiState.transportMode == TransportMode.SIMULATOR,
        isHc05Connected = uiState.health.status == ConnectionStatus.CONNECTED,
        lastPacketAgeMs = uiState.health.lastPacketAgeMs,
        isStaleWarning = uiState.health.isStaleWarning,
        vbatVolts = uiState.calibratedVbat,
        vminVolts = uiState.calibratedVmin,
        batteryPercent = uiState.batteryPercent,
        vminAlarm = uiState.vminAlarm,
        batteryChemistry = uiState.settings.batteryChemistry,
        gndOk = true,
        isEstopActive = uiState.isEstopActive,
        isEstopUnconfirmed = uiState.isEstopActive &&
            uiState.transportMode == TransportMode.HC05_LIVE &&
            uiState.telemetry.estopActive != true,
        stopReason = uiState.telemetry.stopReason,
        darkTheme = uiState.settings.darkTheme
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isCompactPhone = maxWidth < 600.dp
        val isLandscape = maxWidth > maxHeight
        val isShortHeight = maxHeight < 500.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopStatusBar(
                    state = topBarState,
                    isCompactPhone = isCompactPhone,
                    onToggleTransportMode = {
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
                        containerColor = MaterialTheme.colorScheme.background,
                        tonalElevation = 0.dp
                    ) {
                        MausDestination.entries.forEach { dest ->
                            NavigationBarItem(
                                selected = uiState.selectedDestination == dest,
                                onClick = { onSelectDestination(dest) },
                                icon = { Icon(dest.icon, contentDescription = dest.title) },
                                label = {
                                    Text(
                                        text = dest.shortTitle,
                                        maxLines = 1,
                                        softWrap = false,
                                        fontSize = 11.sp
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = Color.White,
                                    selectedTextColor = MaterialTheme.colorScheme.onBackground,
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
                            .width(if (isShortHeight) 62.dp else 80.dp)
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
                                    onClick = { onSelectDestination(dest) },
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
                                            tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (!isShortHeight) {
                                            Text(
                                                text = dest.shortTitle,
                                                maxLines = 1,
                                                softWrap = false,
                                                fontSize = 10.sp,
                                                color = if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                val contentMod = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)

                when (uiState.selectedDestination) {
                    MausDestination.OVERVIEW -> OverviewScreen(
                        uiState = uiState,
                        isLandscape = isLandscape,
                        onResetVmin = onResetVmin,
                        onOpenWiringGuide = { showWiringSheet = true },
                        onClearEventLog = onClearEventLog,
                        buildCsv = buildCsv,
                        modifier = contentMod
                    )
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
                    MausDestination.CONTROL_TEST -> ControlTestScreen(
                        uiState = uiState,
                        isLandscape = isLandscape,
                        onVirtualSticksChanged = onVirtualSticksChanged,
                        onTurretHoldChanged = onTurretHoldChanged,
                        onFireCannon = { onTriggerQuickSound(3) },
                        onMgHoldChanged = onMgHoldChanged,
                        onToggleCh3KillSwitch = onToggleCh3KillSwitch,
                        onToggleLogicBatteryLow = onToggleLogicBatteryLow,
                        onToggleSimAudioMute = onToggleSimAudioMute,
                        onStartTurretHome = onStartTurretHome,
                        onToggleAutoDrive = onToggleAutoDrive,
                        onStartAutoFire = onStartAutoFire,
                        onStartPreFlight = onStartPreFlight,
                        onSimulateVoltageSag = onSimulateVoltageSag,
                        onSimulateFailSafe = onSimulateFailSafe,
                        onSetEk2Mode = onSetEk2Mode,
                        onSetEk2Target = onSetEk2Target,
                        onSetEk2PulseX10 = onSetEk2PulseX10,
                        onSetEk2SweepSpeed = onSetEk2SweepSpeed,
                        onSetD9SafeClamp = onSetD9SafeClamp,
                        modifier = contentMod
                    )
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
                        modifier = contentMod
                    )
                }
            }
        }
    }
}
