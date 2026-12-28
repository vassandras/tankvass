package hu.maus145.dashboard.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import hu.maus145.dashboard.audio.SimulatorAudioEngine
import hu.maus145.dashboard.data.DrivingProfileId
import hu.maus145.dashboard.data.PersistedAppSettings
import hu.maus145.dashboard.data.ProfilePresets
import hu.maus145.dashboard.data.SettingsRepository
import hu.maus145.dashboard.data.TurretHomeMode
import hu.maus145.dashboard.domain.BatteryChemistry
import hu.maus145.dashboard.domain.BatteryEstimator
import hu.maus145.dashboard.domain.EstopAction
import hu.maus145.dashboard.domain.EstopSync
import hu.maus145.dashboard.domain.PhoneSticks
import hu.maus145.dashboard.domain.VminAlarmLevel
import hu.maus145.dashboard.firmware.Stk500v1Flasher
import hu.maus145.dashboard.firmware.UsbSerialDeviceInfo
import hu.maus145.dashboard.protocol.BenediniAction
import hu.maus145.dashboard.protocol.BenediniFrame
import hu.maus145.dashboard.protocol.DirectDriveFrame
import hu.maus145.dashboard.protocol.Ek2Mode
import hu.maus145.dashboard.protocol.Ek2Target
import hu.maus145.dashboard.protocol.Ek2TesterFrame
import hu.maus145.dashboard.protocol.MausProtocol
import hu.maus145.dashboard.protocol.SystemCommand
import hu.maus145.dashboard.protocol.TelemetrySnapshot
import hu.maus145.dashboard.protocol.TuningFrame
import hu.maus145.dashboard.transport.BluetoothSppTransport
import hu.maus145.dashboard.transport.ConnectionHealth
import hu.maus145.dashboard.transport.ConnectionStatus
import hu.maus145.dashboard.transport.PairedBluetoothDevice
import hu.maus145.dashboard.transport.SimulatorTankTransport
import hu.maus145.dashboard.transport.TankTransport
import hu.maus145.dashboard.transport.TransportMode
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class LogLevel { INFO, OK, WARN, CRIT }

data class EventLogEntry(
    val timestamp: String,
    val source: String,
    val level: LogLevel,
    val message: String
)

data class TankUiState(
    val selectedDestination: MausDestination = MausDestination.OVERVIEW,
    val settings: PersistedAppSettings = PersistedAppSettings(),
    val transportMode: TransportMode = TransportMode.SIMULATOR,
    val health: ConnectionHealth = ConnectionHealth(),
    val telemetry: TelemetrySnapshot = TelemetrySnapshot(1500, 1500, 1500, 1500, 1500, 1500, 8.4f, 8.0f, 25, 1, 0),
    val calibratedVbat: Float = 8.4f,
    val calibratedVmin: Float = 8.0f,
    val batteryPercent: Int = 93,
    val vminAlarm: VminAlarmLevel = VminAlarmLevel.OK,
    val logicAlarm: VminAlarmLevel = VminAlarmLevel.NO_DATA,
    val isEstopActive: Boolean = false,
    val isSyncingTuning: Boolean = false,
    val pairedDevices: List<PairedBluetoothDevice> = emptyList(),
    val uartLog: List<String> = emptyList(),
    val eventLog: List<EventLogEntry> = emptyList(),
    val d9Us: Int = 1500,
    val turretEstimatedDeg: Float = 0f,
    val smartStatusText: String = "Készenlét",
    val isAutoDriveActive: Boolean = false,
    val isPreFlightRunning: Boolean = false,
    val cannonShotCounter: Int = 0,
    val isMgFiring: Boolean = false,
    val ek2Mode: Ek2Mode = Ek2Mode.OFF,
    val ek2Target: Ek2Target = Ek2Target.ALL,
    val ek2PulseX10Us: Int = 150,
    val ek2SweepSpeed: Int = 40,
    val d9SafeClamp: Boolean = true,
    val activeBenediniHoldPos: Int? = null,
    val usbDevices: List<UsbSerialDeviceInfo> = emptyList(),
    val isFlashingFirmware: Boolean = false,
    val firmwareFlashProgress: Int = 0,
    val firmwareFlashStatus: String = "Csatlakoztasd az Arduinót USB-OTG kábellel",
    val virtualCh3KillActive: Boolean = false,
    val isLogicBatteryLowSimulated: Boolean = false,
    val isSimAudioMuted: Boolean = false,
    /** Tolatás előtt az ESC 2 s semlegest vár. */
    val isReverseHeld: Boolean = false,
    val autoExpandUsbFlash: Boolean = false
)

private const val PHONE_FRAME_MS = 100L
private const val PHONE_RELEASE_MS = 1000L
private const val REVERSE_NOTICE_MS = 300L

class TankViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = SettingsRepository(application)
    private val simulatorTransport = SimulatorTankTransport(viewModelScope)
    private val bluetoothTransport = BluetoothSppTransport(application, viewModelScope)
    private val usbFlasher = Stk500v1Flasher(application)
    private val simAudio = SimulatorAudioEngine()

    private var activeTransport: TankTransport = simulatorTransport

    private val _uiState = MutableStateFlow(TankUiState())
    val uiState: StateFlow<TankUiState> = _uiState.asStateFlow()

    private var transportObserverJob: Job? = null
    private var tuningDebounceJob: Job? = null
    private var heartbeatJob: Job? = null
    private var estopSyncJob: Job? = null
    private val estopSync = EstopSync()
    private var smartRoutineJob: Job? = null
    private var phoneDriveJob: Job? = null
    private var sticks = PhoneSticks()
    private var lastLoggedAlarm: VminAlarmLevel = VminAlarmLevel.OK
    private var lastLoggedLogicAlarm: VminAlarmLevel = VminAlarmLevel.NO_DATA
    private var startupAutoConnectAttempted = false
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    init {
        addEvent("RENDSZER", LogLevel.OK, "TankVass inicializálva (SZIMULÁTOR mód, 9600 bps emuláció).")
        observeSettings()
        bindTransport(simulatorTransport)
    }

    private fun observeSettings() {
        viewModelScope.launch {
            repository.settingsFlow.collectLatest { persisted ->
                simulatorTransport.setBattery(persisted.batteryChemistry)
                _uiState.update { state ->
                    val calVbat = BatteryEstimator.applyCalibration(state.telemetry.vbatVolts, persisted.vCalFactor)
                    val calVmin = BatteryEstimator.applyCalibration(state.telemetry.vminVolts, persisted.vCalFactor)
                    state.copy(
                        settings = persisted,
                        calibratedVbat = calVbat,
                        calibratedVmin = calVmin,
                        batteryPercent = BatteryEstimator.estimatePercent(calVbat, persisted.batteryChemistry),
                        vminAlarm = BatteryEstimator.evaluateVminAlarm(calVmin, persisted.batteryChemistry)
                    )
                }
                if (!startupAutoConnectAttempted) {
                    startupAutoConnectAttempted = true
                    val savedAddr = persisted.lastHc05Address
                    if (!savedAddr.isNullOrBlank()) {
                        tryAutoConnectSavedHc05(savedAddr)
                    }
                }
            }
        }
    }

    private fun tryAutoConnectSavedHc05(address: String) {
        viewModelScope.launch {
            val res = bluetoothTransport.connect(address)
            if (res.isSuccess) {
                simulatorTransport.disconnect()
                _uiState.update { it.copy(transportMode = TransportMode.HC05_LIVE, isEstopActive = false) }
                bindTransport(bluetoothTransport)
                addEvent("HC-05", LogLevel.OK, "Automatikusan kapcsolódva a mentett HC-05-höz ($address).")
                sendTuningImmediate(_uiState.value.settings.activeTuning)
                startHeartbeatLoop()
                startEstopSyncLoop()
            } else {
                addEvent("HC-05", LogLevel.INFO, "Mentett HC-05 nem elérhető indításkor — Szimulátor aktív.")
            }
        }
    }

    fun onUsbArduinoAttached() {
        refreshUsbDevices()
        _uiState.update {
            it.copy(
                selectedDestination = MausDestination.PROGRAMMING,
                autoExpandUsbFlash = true
            )
        }
        addEvent("USB-OTG", LogLevel.INFO, "Arduino USB-OTG észlelve — Plug & Play telepítő megnyitva.")
    }

    private fun bindTransport(transport: TankTransport) {
        activeTransport = transport
        transportObserverJob?.cancel()
        transportObserverJob = viewModelScope.launch {
            launch {
                transport.health.collect { h ->
                    _uiState.update { it.copy(health = h) }
                    if (h.isConnectionLost && !_uiState.value.isEstopActive) {
                        addEvent("HC-05", LogLevel.CRIT, "Telemetria időtúllépés (> 1500 ms)! Helyi Fail-Safe aktiválva.")
                        _uiState.update { it.copy(isEstopActive = true) }
                    }
                }
            }
            launch {
                transport.telemetry.collect { snap ->
                    val persisted = _uiState.value.settings
                    val calVbat = BatteryEstimator.applyCalibration(snap.vbatVolts, persisted.vCalFactor)
                    val calVmin = BatteryEstimator.applyCalibration(snap.vminVolts, persisted.vCalFactor)
                    val alarm = BatteryEstimator.evaluateVminAlarm(calVmin, persisted.batteryChemistry)
                    val logicAlarm = BatteryEstimator.evaluateVminAlarm(snap.logicVolts ?: 0f, BatteryChemistry.LIPO_3S)
                    if (logicAlarm != lastLoggedLogicAlarm) {
                        lastLoggedLogicAlarm = logicAlarm
                        val volts = String.format(Locale.US, "%.1f", snap.logicVolts ?: 0f)
                        when (logicAlarm) {
                            VminAlarmLevel.CRITICAL ->
                                addEvent("TÁPELLÁTÁS", LogLevel.CRIT, "A vezérlőakku lemerült ($volts V). Állj le és töltsd fel!")
                            VminAlarmLevel.WARNING ->
                                addEvent("TÁPELLÁTÁS", LogLevel.WARN, "A vezérlőakku merül ($volts V).")
                            VminAlarmLevel.WRONG_BATTERY ->
                                addEvent("TÁPELLÁTÁS", LogLevel.WARN, "A vezérlőakku feszültsége túl magas ($volts V), 3S kell.")
                            VminAlarmLevel.OK, VminAlarmLevel.NO_DATA -> Unit
                        }
                    }
                    if (alarm != lastLoggedAlarm) {
                        lastLoggedAlarm = alarm
                        when (alarm) {
                            VminAlarmLevel.CRITICAL ->
                                addEvent("TÁPELLÁTÁS", LogLevel.CRIT, "KRITIKUS VMIN < ${persisted.batteryChemistry.critVolts} V (${String.format(Locale.US, "%.1f", calVmin)} V)!")
                            VminAlarmLevel.WARNING ->
                                addEvent("TÁPELLÁTÁS", LogLevel.WARN, "Figyelem: VMIN < ${persisted.batteryChemistry.warnVolts} V (${String.format(Locale.US, "%.1f", calVmin)} V).")
                            VminAlarmLevel.WRONG_BATTERY ->
                                addEvent("TÁPELLÁTÁS", LogLevel.WARN, "Rossz akkutípus: ${persisted.batteryChemistry.displayName} van beállítva, mért VMIN ${String.format(Locale.US, "%.1f", calVmin)} V.")
                            VminAlarmLevel.OK, VminAlarmLevel.NO_DATA -> Unit
                        }
                    }
                    _uiState.update {
                        it.copy(
                            telemetry = snap,
                            calibratedVbat = calVbat,
                            calibratedVmin = calVmin,
                            batteryPercent = BatteryEstimator.estimatePercent(calVbat, persisted.batteryChemistry),
                            vminAlarm = alarm,
                            logicAlarm = logicAlarm
                        )
                    }
                }
            }
            launch {
                transport.uartLog.collect { log ->
                    _uiState.update { it.copy(uartLog = log) }
                }
            }
        }
    }

    fun selectDestination(dest: MausDestination) {
        updateSticks(PhoneSticks())
        _uiState.update { it.copy(selectedDestination = dest) }
    }

    fun toggleTheme() {
        val next = !_uiState.value.settings.darkTheme
        viewModelScope.launch { repository.saveDarkTheme(next) }
    }

    fun switchTransportMode(mode: TransportMode) {
        if (_uiState.value.transportMode == mode) return
        viewModelScope.launch {
            stopAllSmartRoutines(sendNeutral = false)
            activeTransport.disconnect()
            heartbeatJob?.cancel()
            _uiState.update { it.copy(transportMode = mode, isEstopActive = false) }
            if (mode == TransportMode.SIMULATOR) {
                bindTransport(simulatorTransport)
                simulatorTransport.connect()
                addEvent("MOD", LogLevel.INFO, "Átváltva SZIMULÁTOR módba.")
            } else {
                bindTransport(bluetoothTransport)
                refreshPairedDevices()
                addEvent("MOD", LogLevel.INFO, "Átváltva ÉLES HC-05 módba. Válasszon párosított eszközt.")
            }
        }
    }

    fun refreshPairedDevices() {
        bluetoothTransport.listPairedDevices()
            .onSuccess { list -> _uiState.update { it.copy(pairedDevices = list) } }
            .onFailure { err -> addEvent("HC-05", LogLevel.WARN, err.message ?: "Bluetooth nem elérhető") }
    }

    fun connectHc05(address: String) {
        viewModelScope.launch {
            if (_uiState.value.transportMode != TransportMode.HC05_LIVE) {
                switchTransportMode(TransportMode.HC05_LIVE)
            }
            bluetoothTransport.connect(address)
                .onSuccess {
                    repository.saveLastHc05Address(address)
                    addEvent("HC-05", LogLevel.OK, "Kapcsolódva: $address (9600 bps, 8N1)")
                    sendTuningImmediate(_uiState.value.settings.activeTuning)
                    startHeartbeatLoop()
                    startEstopSyncLoop()
                }
                .onFailure { err ->
                    addEvent("HC-05", LogLevel.CRIT, err.message ?: "Kapcsolódási hiba")
                }
        }
    }

    fun disconnectHc05() {
        viewModelScope.launch {
            heartbeatJob?.cancel()
            bluetoothTransport.disconnect()
            addEvent("HC-05", LogLevel.WARN, "HC-05 kapcsolat bontva.")
        }
    }

    private fun startHeartbeatLoop() {
        heartbeatJob?.cancel()
        heartbeatJob = viewModelScope.launch {
            while (isActive && _uiState.value.transportMode == TransportMode.HC05_LIVE) {
                delay(250L)
                if (_uiState.value.health.status == ConnectionStatus.CONNECTED) {
                    activeTransport.sendFrame(MausProtocol.encodeSystem(SystemCommand.HEARTBEAT))
                }
            }
        }
    }

    private fun startEstopSyncLoop() {
        estopSyncJob?.cancel()
        estopSync.reset()
        estopSyncJob = viewModelScope.launch {
            while (isActive && _uiState.value.transportMode == TransportMode.HC05_LIVE) {
                delay(EstopSync.TICK_MS)
                if (bluetoothTransport.health.value.status != ConnectionStatus.CONNECTED) continue
                val controllerActive = bluetoothTransport.telemetry.value.estopActive
                when (estopSync.tick(_uiState.value.isEstopActive, controllerActive)) {
                    EstopAction.SEND_ACTIVATE ->
                        bluetoothTransport.sendFrame(MausProtocol.encodeSystem(SystemCommand.ACTIVATE_ESTOP))
                    EstopAction.SEND_RELEASE ->
                        bluetoothTransport.sendFrame(MausProtocol.encodeSystem(SystemCommand.RELEASE_ESTOP))
                    EstopAction.LATCH_UI -> {
                        triggerEstop()
                        addEvent("VÉSZSTOP", LogLevel.CRIT, "A vezérlő leállt: ${bluetoothTransport.telemetry.value.stopReason?.displayName ?: "Fail-Safe"}.")
                    }
                    EstopAction.NONE -> Unit
                }
            }
        }
    }

    fun updateTuning(profileId: DrivingProfileId, tuning: TuningFrame) {
        viewModelScope.launch { repository.saveActiveTuning(profileId, tuning) }
        _uiState.update { it.copy(isSyncingTuning = true) }
        tuningDebounceJob?.cancel()
        tuningDebounceJob = viewModelScope.launch {
            delay(200L)
            sendTuningImmediate(tuning)
        }
    }

    fun applyProfile(profileId: DrivingProfileId) {
        val target = when (profileId) {
            DrivingProfileId.INDOOR -> ProfilePresets.INDOOR
            DrivingProfileId.OUTDOOR -> ProfilePresets.OUTDOOR
            DrivingProfileId.CUSTOM -> _uiState.value.settings.customProfile ?: return
        }
        viewModelScope.launch {
            repository.saveActiveTuning(profileId, target)
            sendTuningImmediate(target)
            addEvent("PROFIL", LogLevel.OK, "Profil betöltve: ${profileId.displayName}")
        }
    }

    fun saveCustomProfile() {
        val current = _uiState.value.settings.activeTuning
        viewModelScope.launch {
            repository.saveCustomProfile(current)
            sendTuningImmediate(current)
            addEvent("PROFIL", LogLevel.OK, "Egyéni profil mentve (${current.maxSpeedPct}% max, ${current.slewRatePct}% rámpa).")
        }
    }

    fun updateBatteryConfig(chemistry: BatteryChemistry, vCalFactor: Float) {
        viewModelScope.launch { repository.saveBatteryConfig(chemistry, vCalFactor) }
    }

    fun updateTurretHomeMode(mode: TurretHomeMode) {
        viewModelScope.launch { repository.saveTurretHomeMode(mode) }
    }

    fun toggleWiringChecklist(itemId: String) {
        viewModelScope.launch { repository.toggleWiringChecklistItem(itemId) }
    }

    fun triggerEstop() {
        stopAllSmartRoutines(sendNeutral = false)
        _uiState.update {
            it.copy(
                isEstopActive = true,
                d9Us = 1500,
                isMgFiring = false,
                ek2Mode = Ek2Mode.OFF,
                ek2PulseX10Us = 150,
                activeBenediniHoldPos = null
            )
        }
        viewModelScope.launch {
            activeTransport.sendFrame(MausProtocol.encodeSystem(SystemCommand.ACTIVATE_ESTOP))
            addEvent("VÉSZSTOP", LogLevel.CRIT, "VÉSZSTOP aktiválva! Minden kimenet 1500 µs semlegesbe zárolva.")
        }
        if (_uiState.value.transportMode == TransportMode.SIMULATOR && !_uiState.value.isSimAudioMuted) {
            simAudio.playAlarmBeep(critical = true)
        }
    }

    fun releaseEstop() {
        estopSync.requestRelease()
        _uiState.update { it.copy(isEstopActive = false) }
        viewModelScope.launch {
            activeTransport.sendFrame(MausProtocol.encodeSystem(SystemCommand.RELEASE_ESTOP))
            addEvent("VÉSZSTOP", LogLevel.OK, "Vészstop feloldva. Rendszer készenlétben.")
        }
    }

    fun onAppBackgrounded() {
        if (!_uiState.value.isEstopActive) {
            triggerEstop()
            addEvent("ÉLETCIKLUS", LogLevel.WARN, "Háttérbe lépés (ON_STOP) → automatikus 1500 µs Fail-Safe.")
        }
    }

    fun resetVmin() {
        viewModelScope.launch {
            activeTransport.sendFrame(MausProtocol.encodeSystem(SystemCommand.RESET_VMIN))
            addEvent("TÁPELLÁTÁS", LogLevel.INFO, "VMIN mélypont nullázva.")
        }
    }

    fun sendFrame(bytes: ByteArray) {
        viewModelScope.launch {
            activeTransport.sendFrame(bytes)
                .onFailure { err -> addEvent("UART", LogLevel.WARN, err.message ?: "Küldési hiba") }
        }
    }

    fun setDriveStick(steer: Float, throttle: Float) = updateSticks(sticks.copy(steer = steer, throttle = throttle))

    fun setAimStick(turret: Float, gun: Float) = updateSticks(sticks.copy(turret = turret, gun = gun))

    fun centerTurret() {
        if (_uiState.value.transportMode == TransportMode.SIMULATOR) simulatorTransport.centerTurret()
    }

    /** Telefonról egyelőre csak a szimulátor vezethető, éles módban a Futaba vezet (R05). */
    private fun updateSticks(next: PhoneSticks) {
        val state = _uiState.value
        val allowed = state.transportMode == TransportMode.SIMULATOR && !state.isEstopActive
        sticks = if (allowed) next else PhoneSticks()
        simulatorTransport.setGunInput(sticks.gun)
        if (!sticks.isNeutral && phoneDriveJob?.isActive != true) startPhoneDrive()
    }

    /** Elengedés után a kör még addig küld semlegest, amíg a gázrámpa leér, majd visszaadja a vezérlést az adónak. */
    private fun startPhoneDrive() {
        val held = sticks
        stopAllSmartRoutines(sendNeutral = false)
        sticks = held
        phoneDriveJob = viewModelScope.launch {
            var idleMs = 0L
            var reverseWaitMs = 0L
            while (idleMs < PHONE_RELEASE_MS) {
                val frame = sticks.toFrame(_uiState.value.settings.activeTuning)
                activeTransport.sendFrame(MausProtocol.encodeDirectDrive(frame))
                val telemetry = _uiState.value.telemetry
                val waiting = (frame.d6X10Us < 145 && telemetry.d6Us >= 1500) || (frame.d7X10Us < 145 && telemetry.d7Us >= 1500)
                reverseWaitMs = if (waiting) reverseWaitMs + PHONE_FRAME_MS else 0L
                _uiState.update { it.copy(isReverseHeld = reverseWaitMs > REVERSE_NOTICE_MS) }
                idleMs = if (sticks.isNeutral) idleMs + PHONE_FRAME_MS else 0L
                delay(PHONE_FRAME_MS)
            }
            releasePhoneControl()
        }
    }

    private suspend fun releasePhoneControl() {
        activeTransport.sendFrame(MausProtocol.encodeEk2Tester(Ek2TesterFrame(Ek2Mode.OFF, Ek2Target.ALL, 150)))
        _uiState.update { it.copy(isReverseHeld = false) }
    }

    fun simulateVoltageSag() {
        if (_uiState.value.transportMode == TransportMode.SIMULATOR) {
            simulatorTransport.triggerSimulatedVoltageSag()
            if (!_uiState.value.isSimAudioMuted) simAudio.playAlarmBeep(critical = true)
        }
    }

    fun toggleSimulatedLogicBatteryLow() {
        if (_uiState.value.transportMode == TransportMode.SIMULATOR) {
            val active = simulatorTransport.toggleSimulatedLogicBatteryLow()
            _uiState.update { it.copy(isLogicBatteryLowSimulated = active) }
            if (active && !_uiState.value.isSimAudioMuted) simAudio.playAlarmBeep(critical = true)
        }
    }

    fun toggleVirtualCh3KillSwitch() {
        if (_uiState.value.transportMode == TransportMode.SIMULATOR) {
            val next = !_uiState.value.virtualCh3KillActive
            simulatorTransport.setCh3KillSwitch(next)
            _uiState.update { it.copy(virtualCh3KillActive = next) }
            addEvent("R617FS", if (next) LogLevel.WARN else LogLevel.OK, if (next) "CH3 Kill Switch AKTÍV (<1200 µs)." else "CH3 Kill Switch feloldva.")
        }
    }

    fun toggleSimAudioMute() {
        _uiState.update { it.copy(isSimAudioMuted = !it.isSimAudioMuted) }
    }

    fun setTurretManualHold(direction: Int) {
        if (_uiState.value.isEstopActive && direction != 0) return
        val pulseX10 = when {
            direction < 0 -> 143
            direction > 0 -> 157
            else -> 150
        }.coerceIn(140, 160) // R02 szigorú 1400-1600 us védelem
        _uiState.update { it.copy(d9Us = pulseX10 * 10) }
        val mode = if (direction == 0) Ek2Mode.OFF else Ek2Mode.MANUAL
        sendFrame(MausProtocol.encodeEk2Tester(Ek2TesterFrame(mode, Ek2Target.D9_TURRET_SPINDLE, pulseX10)))
    }

    fun simulateFailSafe() {
        if (_uiState.value.transportMode == TransportMode.SIMULATOR) {
            simulatorTransport.triggerSimulatedFailSafe()
            addEvent("R617FS", LogLevel.WARN, "Fail-Safe szimulálva (CH3).")
        }
    }

    fun triggerQuickSound(pos: Int) {
        if (_uiState.value.isEstopActive) return
        if (pos == 3) {
            _uiState.update { it.copy(cannonShotCounter = it.cannonShotCounter + 1) }
            if (_uiState.value.transportMode == TransportMode.SIMULATOR && !_uiState.value.isSimAudioMuted) {
                simAudio.playCannonBoom()
            }
        }
        sendFrame(MausProtocol.encodeBenedini(BenediniFrame(pos, BenediniAction.TRIGGER)))
        addEvent("TBS5 II", LogLevel.INFO, "Gyors hangtrigger: Pos $pos")
    }

    fun setMgHold(active: Boolean) {
        if (_uiState.value.isEstopActive && active) return
        _uiState.update { it.copy(isMgFiring = active) }
        val action = if (active) BenediniAction.HOLD_START else BenediniAction.STOP_RELEASE
        sendFrame(MausProtocol.encodeBenedini(BenediniFrame(5, action)))
        if (active && _uiState.value.transportMode == TransportMode.SIMULATOR && !_uiState.value.isSimAudioMuted) {
            simAudio.playMgBurst()
        }
    }

    fun zeroTurretReference() {
        _uiState.update { it.copy(turretEstimatedDeg = 0f, smartStatusText = "Torony 0° referencia rögzítve") }
        addEvent("TORONY", LogLevel.INFO, "Torony aktuális pozíciója 0°-ra nullázva.")
    }

    fun startTurretHome() {
        if (_uiState.value.isEstopActive) return
        stopAllSmartRoutines(sendNeutral = false)
        smartRoutineJob = viewModelScope.launch {
            val mode = _uiState.value.settings.turretHomeMode
            if (mode == TurretHomeMode.SERVO_1500) {
                _uiState.update { it.copy(d9Us = 1500, turretEstimatedDeg = 0f, smartStatusText = "Torony Home: Szervó 1500 µs") }
                sendFrame(MausProtocol.encodeEk2Tester(Ek2TesterFrame(Ek2Mode.NEUTRAL, Ek2Target.D9_TURRET_SPINDLE, 150)))
            } else {
                _uiState.update { it.copy(smartStatusText = "Torony Home → 0°…") }
                val startDeg = _uiState.value.turretEstimatedDeg
                val pulseX10 = if (startDeg > 0f) 145 else if (startDeg < 0f) 155 else 150
                _uiState.update { it.copy(d9Us = pulseX10 * 10) }
                sendFrame(MausProtocol.encodeEk2Tester(Ek2TesterFrame(Ek2Mode.MANUAL, Ek2Target.D9_TURRET_SPINDLE, pulseX10)))
                delay(700L)
                _uiState.update { it.copy(d9Us = 1500, turretEstimatedDeg = 0f, smartStatusText = "Torony Home: 0° kész") }
                sendFrame(MausProtocol.encodeEk2Tester(Ek2TesterFrame(Ek2Mode.OFF, Ek2Target.D9_TURRET_SPINDLE, 150)))
            }
            addEvent("OKOS", LogLevel.OK, "Torony Home végrehajtva (${mode.displayName}).")
        }
    }

    fun toggleAutoDrive(elevatedTracksConfirmed: Boolean) {
        if (_uiState.value.isEstopActive) return
        if (_uiState.value.isAutoDriveActive) {
            stopAllSmartRoutines(sendNeutral = true)
            return
        }
        val isLive = _uiState.value.transportMode == TransportMode.HC05_LIVE
        if (isLive && !elevatedTracksConfirmed) {
            addEvent("BIZTONSÁG", LogLevel.WARN, "Éles Auto menet megtagadva emelt-lánctalpas megerősítés nélkül.")
            return
        }

        stopAllSmartRoutines(sendNeutral = false)
        _uiState.update { it.copy(isAutoDriveActive = true, smartStatusText = "Auto menet aktív") }
        addEvent("OKOS", LogLevel.INFO, if (isLive) "Éles Auto menet elindítva (max. 35% padteszt)." else "Szimulált Auto menet elindítva.")

        smartRoutineJob = viewModelScope.launch {
            var t = 0f
            while (isActive && _uiState.value.isAutoDriveActive && !_uiState.value.isEstopActive) {
                t += 0.1f
                if (_uiState.value.transportMode == TransportMode.SIMULATOR) {
                    val steer = (1500 + kotlin.math.sin(t) * 260).toInt()
                    simulatorTransport.setVirtualSticks(1780, steer)
                } else {
                    // Éles módban szigorúan max 35% (~1500 ± 175 µs -> 167/133 x10µs)
                    val deltaX10 = (kotlin.math.sin(t) * 10).toInt()
                    val d6 = (162 + deltaX10).coerceIn(132, 168)
                    val d7 = (162 - deltaX10).coerceIn(132, 168)
                    sendFrame(MausProtocol.encodeDirectDrive(DirectDriveFrame(d6, d7, 150)))
                }
                delay(150L)
            }
        }
    }

    fun startAutoFire() {
        if (_uiState.value.isEstopActive) return
        stopAllSmartRoutines(sendNeutral = false)
        smartRoutineJob = viewModelScope.launch {
            _uiState.update { it.copy(smartStatusText = "Auto lövés: 128 mm ágyú…") }
            triggerQuickSound(3)
            delay(650L)
            if (!_uiState.value.isEstopActive) {
                _uiState.update { it.copy(smartStatusText = "Auto lövés: MG-34 sorozat…") }
                setMgHold(true)
                delay(1200L)
                setMgHold(false)
                _uiState.update { it.copy(smartStatusText = "Auto lövés kész") }
            }
        }
    }

    fun startPreFlightCheck(elevatedTracksConfirmed: Boolean) {
        if (_uiState.value.isEstopActive) return
        val isLive = _uiState.value.transportMode == TransportMode.HC05_LIVE
        if (isLive && !elevatedTracksConfirmed) return

        stopAllSmartRoutines(sendNeutral = false)
        _uiState.update { it.copy(isPreFlightRunning = true, smartStatusText = "Pre-Flight: 1/5 VBAT ellenőrzés…") }
        smartRoutineJob = viewModelScope.launch {
            val vbatOk = _uiState.value.calibratedVbat >= _uiState.value.settings.batteryChemistry.critVolts
            addEvent("PRE-FLIGHT", if (vbatOk) LogLevel.OK else LogLevel.CRIT, "1/5 VBAT = ${String.format(Locale.US, "%.1f", _uiState.value.calibratedVbat)} V")
            delay(650L)

            _uiState.update { it.copy(smartStatusText = "Pre-Flight: 2/5 D6 Bal ESC próba…") }
            holdDirectDrive(DirectDriveFrame(162, 150, 150), 700L)

            _uiState.update { it.copy(smartStatusText = "Pre-Flight: 3/5 D7 Jobb ESC próba…") }
            holdDirectDrive(DirectDriveFrame(150, 162, 150), 700L)

            _uiState.update { it.copy(smartStatusText = "Pre-Flight: 4/5 D8 Hang + D9 Torony (1550 µs)…", d9Us = 1550) }
            triggerQuickSound(2)
            holdDirectDrive(DirectDriveFrame(150, 150, 155), 700L)

            sendFrame(MausProtocol.encodeDirectDrive(DirectDriveFrame(150, 150, 150)))
            sendFrame(MausProtocol.encodeEk2Tester(Ek2TesterFrame(Ek2Mode.OFF, Ek2Target.ALL, 150)))
            val resultText = if (vbatOk) "PASS (1500 µs)" else "FAIL (Alacsony VBAT)"
            _uiState.update {
                it.copy(
                    isPreFlightRunning = false,
                    d9Us = 1500,
                    smartStatusText = "Pre-Flight: 5/5 $resultText"
                )
            }
            addEvent("PRE-FLIGHT", if (vbatOk) LogLevel.OK else LogLevel.CRIT, "Öndiagnosztika vége: $resultText")
        }
    }

    /** A vezérlő watchdogja csak friss 203-as kereteket fogad el, ezért a tartott értéket ismételni kell. */
    private suspend fun holdDirectDrive(frame: DirectDriveFrame, durationMs: Long) {
        var elapsedMs = 0L
        while (elapsedMs < durationMs) {
            sendFrame(MausProtocol.encodeDirectDrive(frame))
            delay(100L)
            elapsedMs += 100L
        }
    }

    fun stopAllSmartRoutines(sendNeutral: Boolean = true) {
        smartRoutineJob?.cancel()
        smartRoutineJob = null
        sticks = PhoneSticks()
        if (phoneDriveJob?.isActive == true) {
            phoneDriveJob?.cancel()
            viewModelScope.launch { releasePhoneControl() }
        }
        _uiState.update {
            it.copy(
                isAutoDriveActive = false,
                isPreFlightRunning = false,
                isMgFiring = false,
                smartStatusText = "Készenlét"
            )
        }
        if (_uiState.value.transportMode == TransportMode.SIMULATOR) {
            simulatorTransport.setVirtualSticks(1500, 1500)
        }
        if (sendNeutral) {
            sendFrame(MausProtocol.encodeDirectDrive(DirectDriveFrame(150, 150, 150)))
            sendFrame(MausProtocol.encodeEk2Tester(Ek2TesterFrame(Ek2Mode.OFF, Ek2Target.ALL, 150)))
        }
    }

    fun clearEventLog() {
        _uiState.update { it.copy(eventLog = emptyList()) }
    }

    fun buildEventLogCsv(): String {
        val header = "Idopont,Forras,Szint,Uzenet\n"
        val rows = _uiState.value.eventLog.joinToString("\n") { e ->
            val escaped = e.message.replace("\"", "\"\"")
            "\"${e.timestamp}\",\"${e.source}\",\"${e.level.name}\",\"$escaped\""
        }
        return header + rows
    }

    fun setEk2Mode(mode: Ek2Mode) {
        if (_uiState.value.isEstopActive && mode != Ek2Mode.OFF) return
        val s = _uiState.value
        val isD9 = s.ek2Target == Ek2Target.D9_TURRET_SPINDLE
        val safeMode = if (isD9 && s.d9SafeClamp && mode == Ek2Mode.TO_SWEEP) Ek2Mode.NEUTRAL else mode
        val nextPulse = if (safeMode == Ek2Mode.NEUTRAL || safeMode == Ek2Mode.OFF) 150 else s.ek2PulseX10Us
        val frame = Ek2TesterFrame(safeMode, s.ek2Target, nextPulse, s.ek2SweepSpeed)
        _uiState.update {
            it.copy(
                ek2Mode = safeMode,
                ek2PulseX10Us = nextPulse,
                d9Us = if (isD9 && safeMode != Ek2Mode.OFF) nextPulse * 10 else if (safeMode == Ek2Mode.OFF) 1500 else it.d9Us
            )
        }
        sendFrame(MausProtocol.encodeEk2Tester(frame, s.d9SafeClamp))
        addEvent("EK2-0939", LogLevel.INFO, "Teszter mód: ${safeMode.name} (Cél: ${s.ek2Target.name})")
    }

    fun setEk2Target(target: Ek2Target) {
        val resetPulse = if (target == Ek2Target.D9_TURRET_SPINDLE) 150 else _uiState.value.ek2PulseX10Us
        val nextMode = if (target == Ek2Target.D9_TURRET_SPINDLE && _uiState.value.d9SafeClamp && _uiState.value.ek2Mode == Ek2Mode.TO_SWEEP) {
            Ek2Mode.NEUTRAL
        } else _uiState.value.ek2Mode
        val frame = Ek2TesterFrame(nextMode, target, resetPulse, _uiState.value.ek2SweepSpeed)
        _uiState.update {
            it.copy(
                ek2Target = target,
                ek2Mode = nextMode,
                ek2PulseX10Us = resetPulse,
                d9Us = if (target == Ek2Target.D9_TURRET_SPINDLE) 1500 else it.d9Us
            )
        }
        sendFrame(MausProtocol.encodeEk2Tester(frame, _uiState.value.d9SafeClamp))
    }

    fun setEk2PulseX10(pulseX10Us: Int) {
        if (_uiState.value.isEstopActive) return
        val s = _uiState.value
        val isD9 = s.ek2Target == Ek2Target.D9_TURRET_SPINDLE
        val clamped = if (isD9 && s.d9SafeClamp) pulseX10Us.coerceIn(140, 160) else pulseX10Us.coerceIn(80, 220)
        val nextMode = if (s.ek2Mode == Ek2Mode.OFF || s.ek2Mode == Ek2Mode.NEUTRAL) Ek2Mode.MANUAL else s.ek2Mode
        val frame = Ek2TesterFrame(nextMode, s.ek2Target, clamped, s.ek2SweepSpeed)
        _uiState.update {
            it.copy(
                ek2Mode = nextMode,
                ek2PulseX10Us = clamped,
                d9Us = if (isD9) clamped * 10 else it.d9Us
            )
        }
        sendFrame(MausProtocol.encodeEk2Tester(frame, s.d9SafeClamp))
    }

    fun setEk2SweepSpeed(speed: Int) {
        val clamped = speed.coerceIn(1, 100)
        val s = _uiState.value
        _uiState.update { it.copy(ek2SweepSpeed = clamped) }
        if (s.ek2Mode == Ek2Mode.TO_SWEEP) {
            sendFrame(MausProtocol.encodeEk2Tester(Ek2TesterFrame(s.ek2Mode, s.ek2Target, s.ek2PulseX10Us, clamped), s.d9SafeClamp))
        }
    }

    fun setD9SafeClamp(enabled: Boolean) {
        val s = _uiState.value
        val clampedPulse = if (enabled && s.ek2Target == Ek2Target.D9_TURRET_SPINDLE) {
            s.ek2PulseX10Us.coerceIn(140, 160)
        } else s.ek2PulseX10Us
        val safeMode = if (enabled && s.ek2Target == Ek2Target.D9_TURRET_SPINDLE && s.ek2Mode == Ek2Mode.TO_SWEEP) {
            Ek2Mode.NEUTRAL
        } else s.ek2Mode
        _uiState.update {
            it.copy(
                d9SafeClamp = enabled,
                ek2Mode = safeMode,
                ek2PulseX10Us = clampedPulse,
                d9Us = if (s.ek2Target == Ek2Target.D9_TURRET_SPINDLE) clampedPulse * 10 else it.d9Us
            )
        }
        if (s.ek2Mode != Ek2Mode.OFF) {
            sendFrame(MausProtocol.encodeEk2Tester(Ek2TesterFrame(safeMode, s.ek2Target, clampedPulse, s.ek2SweepSpeed), enabled))
        }
        addEvent("D9 VÉDELEM", if (enabled) LogLevel.OK else LogLevel.WARN, if (enabled) "D9 1400–1600 µs korlát BE" else "D9 1400–1600 µs korlát FELOLDVA!")
    }

    fun triggerBenediniSound(pos: Int) {
        if (_uiState.value.isEstopActive) return
        if (pos == 3) {
            _uiState.update { it.copy(cannonShotCounter = it.cannonShotCounter + 1) }
            if (_uiState.value.transportMode == TransportMode.SIMULATOR && !_uiState.value.isSimAudioMuted) {
                simAudio.playCannonBoom()
            }
        }
        sendFrame(MausProtocol.encodeBenedini(BenediniFrame(pos, BenediniAction.TRIGGER)))
        addEvent("TBS5 II", LogLevel.INFO, "Encoder Pos $pos Trigger küldve")
    }

    fun setBenediniHold(pos: Int, active: Boolean) {
        if (_uiState.value.isEstopActive && active) return
        _uiState.update {
            it.copy(
                activeBenediniHoldPos = if (active) pos else null,
                isMgFiring = if (pos == 5) active else it.isMgFiring
            )
        }
        val action = if (active) BenediniAction.HOLD_START else BenediniAction.STOP_RELEASE
        sendFrame(MausProtocol.encodeBenedini(BenediniFrame(pos, action)))
        if (active && pos == 5 && _uiState.value.transportMode == TransportMode.SIMULATOR && !_uiState.value.isSimAudioMuted) {
            simAudio.playMgBurst()
        }
        if (active) addEvent("TBS5 II", LogLevel.INFO, "Encoder Pos $pos Hold aktív")
    }

    fun clearUartLog() {
        activeTransport.clearUartLog()
    }

    fun sendTeachNeutral() {
        sendFrame(MausProtocol.encodeBenedini(BenediniFrame(1, BenediniAction.TEACH_NEUTRAL)))
        addEvent("BETANÍTÁS", LogLevel.INFO, "Teach 1. lépés: Semleges (1500 µs) parancs elküldve.")
    }

    fun sendTeachNextStep(pos: Int) {
        sendFrame(MausProtocol.encodeBenedini(BenediniFrame(pos, BenediniAction.TEACH_NEXT_STEP)))
        addEvent("BETANÍTÁS", LogLevel.OK, "Teach lépés rögzítve (Pos $pos).")
    }

    fun sendTeachSkipSound(pos: Int) {
        sendFrame(MausProtocol.encodeBenedini(BenediniFrame(pos, BenediniAction.TEACH_SKIP_SOUND)))
        addEvent("BETANÍTÁS", LogLevel.WARN, "Teach hang kihagyva (Pos $pos).")
    }

    fun sendTeachReadjustment() {
        sendFrame(MausProtocol.encodeBenedini(BenediniFrame(1, BenediniAction.READJUSTMENT)))
        addEvent("BETANÍTÁS", LogLevel.INFO, "Újraszinkronizálás (Readjustment, 1500 µs) elküldve.")
    }

    fun sendBenediniProgPulseD12() {
        if (_uiState.value.isEstopActive) return
        sendFrame(MausProtocol.encodeBenedini(BenediniFrame(1, BenediniAction.PROG_PULSE_D12)))
        addEvent("BETANÍTÁS", LogLevel.INFO, "TBS5 II Prog gomb impulzus (D12, 250 ms) elküldve.")
    }

    fun refreshUsbDevices() {
        val list = usbFlasher.listConnectedUsbDevices()
        _uiState.update {
            it.copy(
                usbDevices = list,
                firmwareFlashStatus = if (list.isEmpty()) "Nem található USB-OTG Arduino eszköz." else "${list.size} USB eszköz észlelve."
            )
        }
    }

    fun flashFirmwareHex(deviceId: Int, hexContent: String, baudRate: Int) {
        if (_uiState.value.isFlashingFirmware) return
        viewModelScope.launch {
            _uiState.update { it.copy(isFlashingFirmware = true, firmwareFlashProgress = 2, firmwareFlashStatus = "Plug & Play telepítés indítása…") }
            val result = if (baudRate <= 0) {
                usbFlasher.flashHexAutoBaud(deviceId, hexContent) { pct, msg ->
                    _uiState.update { it.copy(firmwareFlashProgress = pct, firmwareFlashStatus = msg) }
                }
            } else {
                usbFlasher.flashHex(deviceId, hexContent, baudRate) { pct, msg ->
                    _uiState.update { it.copy(firmwareFlashProgress = pct, firmwareFlashStatus = msg) }
                }
            }
            result.onSuccess {
                _uiState.update { it.copy(isFlashingFirmware = false) }
                addEvent("FIRMWARE", LogLevel.OK, "Arduino firmware sikeresen telepítve USB-OTG-n!")
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isFlashingFirmware = false,
                        firmwareFlashStatus = "Hiba: ${err.message ?: "Ismeretlen hiba"}"
                    )
                }
                addEvent("FIRMWARE", LogLevel.CRIT, "Firmware telepítési hiba: ${err.message}")
            }
        }
    }

    private suspend fun sendTuningImmediate(tuning: TuningFrame) {
        activeTransport.sendFrame(MausProtocol.encodeTuning(tuning))
            .onFailure { err -> addEvent("SZINKRON", LogLevel.WARN, err.message ?: "Beállítás küldési hiba") }
        _uiState.update { it.copy(isSyncingTuning = false) }
    }

    fun addEvent(source: String, level: LogLevel, message: String) {
        val entry = EventLogEntry(
            timestamp = timeFormat.format(Date()),
            source = source,
            level = level,
            message = message
        )
        _uiState.update { state ->
            state.copy(eventLog = (listOf(entry) + state.eventLog).take(200))
        }
    }

    override fun onCleared() {
        super.onCleared()
        heartbeatJob?.cancel()
        estopSyncJob?.cancel()
        tuningDebounceJob?.cancel()
        transportObserverJob?.cancel()
    }
}
