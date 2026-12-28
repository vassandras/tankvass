package hu.maus145.dashboard

import android.Manifest
import android.content.Intent
import android.graphics.Color
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hu.maus145.dashboard.transport.TransportMode
import hu.maus145.dashboard.ui.MausAppShell
import hu.maus145.dashboard.ui.TankViewModel
import hu.maus145.dashboard.ui.theme.MausTheme

class MainActivity : ComponentActivity() {

    private val viewModel: TankViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.BLACK),
            navigationBarStyle = SystemBarStyle.dark(Color.BLACK)
        )

        // R04: Aktív munkamenetben képernyő ébrentartása
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        if (intent?.action == UsbManager.ACTION_USB_DEVICE_ATTACHED) {
            viewModel.onUsbArduinoAttached()
        }

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            val permissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions()
            ) {
                viewModel.refreshPairedDevices()
            }

            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_STOP && !isChangingConfigurations) {
                        viewModel.onAppBackgrounded()
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            MausTheme(darkTheme = uiState.settings.darkTheme) {
                MausAppShell(
                    uiState = uiState,
                    onSelectDestination = viewModel::selectDestination,
                    onRequestBluetoothPermissions = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            permissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.BLUETOOTH_CONNECT,
                                    Manifest.permission.BLUETOOTH_SCAN
                                )
                            )
                        }
                    },
                    onRefreshPairedDevices = viewModel::refreshPairedDevices,
                    onConnectHc05 = viewModel::connectTank,
                    onDisconnectTank = viewModel::disconnectTank,
                    onSwitchToSimulator = { viewModel.switchTransportMode(TransportMode.SIMULATOR) },
                    onToggleTheme = viewModel::toggleTheme,
                    onTriggerEstop = viewModel::triggerEstop,
                    onReleaseEstop = viewModel::releaseEstop,
                    onVirtualSticksChanged = viewModel::setSimulatorSticks,
                    onApplyProfile = viewModel::applyProfile,
                    onSaveCustomProfile = viewModel::saveCustomProfile,
                    onUpdateTuning = viewModel::updateTuning,
                    onUpdateBatteryConfig = viewModel::updateBatteryConfig,
                    onUpdateTurretHomeMode = viewModel::updateTurretHomeMode,
                    onZeroTurretReference = viewModel::zeroTurretReference,
                    onTriggerQuickSound = viewModel::triggerQuickSound,
                    onMgHoldChanged = viewModel::setMgHold,
                    onStartTurretHome = viewModel::startTurretHome,
                    onToggleAutoDrive = viewModel::toggleAutoDrive,
                    onStartAutoFire = viewModel::startAutoFire,
                    onStartPreFlight = viewModel::startPreFlightCheck,
                    onSimulateVoltageSag = viewModel::simulateVoltageSag,
                    onSimulateFailSafe = viewModel::simulateFailSafe,
                    onResetVmin = viewModel::resetVmin,
                    onToggleWiringItem = viewModel::toggleWiringChecklist,
                    onClearEventLog = viewModel::clearEventLog,
                    buildCsv = viewModel::buildEventLogCsv,
                    onSetEk2Mode = viewModel::setEk2Mode,
                    onSetEk2Target = viewModel::setEk2Target,
                    onSetEk2PulseX10 = viewModel::setEk2PulseX10,
                    onSetEk2SweepSpeed = viewModel::setEk2SweepSpeed,
                    onSetD9SafeClamp = viewModel::setD9SafeClamp,
                    onTriggerBenediniSound = viewModel::triggerBenediniSound,
                    onBenediniHoldChanged = viewModel::setBenediniHold,
                    onClearUartLog = viewModel::clearUartLog,
                    onTeachNeutral = viewModel::sendTeachNeutral,
                    onTeachNextStep = viewModel::sendTeachNextStep,
                    onTeachSkipSound = viewModel::sendTeachSkipSound,
                    onTeachReadjustment = viewModel::sendTeachReadjustment,
                    onSendProgPulseD12 = viewModel::sendBenediniProgPulseD12,
                    onRefreshUsbDevices = viewModel::refreshUsbDevices,
                    onFlashFirmware = viewModel::flashFirmwareHex,
                    onTurretHoldChanged = viewModel::setTurretManualHold,
                    onToggleCh3KillSwitch = viewModel::toggleVirtualCh3KillSwitch,
                    onToggleLogicBatteryLow = viewModel::toggleSimulatedLogicBatteryLow,
                    onToggleSimAudioMute = viewModel::toggleSimAudioMute
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == UsbManager.ACTION_USB_DEVICE_ATTACHED) {
            viewModel.onUsbArduinoAttached()
        }
    }
}
