package hu.maus145.dashboard.transport

import hu.maus145.dashboard.domain.BatteryChemistry
import hu.maus145.dashboard.domain.TankMixer
import hu.maus145.dashboard.protocol.AuxCh3Mode
import hu.maus145.dashboard.protocol.AuxCh4Mode
import hu.maus145.dashboard.protocol.MixMode
import hu.maus145.dashboard.protocol.ProtocolConstants
import hu.maus145.dashboard.protocol.SystemCommand
import hu.maus145.dashboard.protocol.TelemetrySnapshot
import hu.maus145.dashboard.protocol.TuningFrame
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * 100%-ban elkülönített 60 FPS fizikai szimulátor mód (R05).
 * Feldolgozza a bináris 255..254 parancsokat és szimulálja a SLEW_RATE-et, a VBAT/VMIN esést és a Fail-Safe-et.
 */
class SimulatorTankTransport(
    private val scope: CoroutineScope,
    private val autoStartLoop: Boolean = true
) : TankTransport {

    private val _health = MutableStateFlow(
        ConnectionHealth(
            mode = TransportMode.SIMULATOR,
            status = ConnectionStatus.CONNECTED,
            deviceLabel = "Szimulátor 60 FPS",
            lastPacketAgeMs = 0L
        )
    )
    override val health: StateFlow<ConnectionHealth> = _health.asStateFlow()

    private val _telemetry = MutableStateFlow(
        TelemetrySnapshot(1500, 1500, 1500, 1500, 1500, 1500, 12.4f, 11.8f, 25, 1, 0)
    )
    override val telemetry: StateFlow<TelemetrySnapshot> = _telemetry.asStateFlow()

    private val _uartLog = MutableStateFlow<List<String>>(
        listOf("SIM: 60 FPS fizikai szimulátor aktív (9600 bps emuláció)")
    )
    override val uartLog: StateFlow<List<String>> = _uartLog.asStateFlow()

    private var tuning = TuningFrame()
    private var estopActive = false
    private var ch1Us = 1500
    private var ch2Us = 1500
    private var d6Us = 1500
    private var d7Us = 1500
    private var d9Us = 1500
    private var testerActive = false
    private var testerTarget = 0
    private var testerUs = 1500
    private var directDriveActive = false
    private var directD6Us = 1500
    private var directD7Us = 1500
    private var benediniPos = 1
    private var failSafeCount = 0
    private var battery = BatteryChemistry.LIPO_3S
    private var vminVolts = 11.8f * voltageScale

    /** A modell 12 V-os akkura készült; 2S-nél arányosan kisebb feszültséget ad. */
    private val voltageScale: Float get() = battery.critVolts / BatteryChemistry.LIPO_3S.critVolts
    private var ch3KillSwitch = false
    private var vccFaultActive = false
    private var loopJob: Job? = null

    init {
        if (autoStartLoop) {
            startLoop()
        }
    }

    fun startLoop() {
        if (loopJob?.isActive == true) return
        loopJob = scope.launch(Dispatchers.Default) {
            while (isActive) {
                delay(16L)
                stepSimulation(0.016f)
            }
        }
    }

    fun setVirtualSticks(newCh1Us: Int, newCh2Us: Int) {
        ch1Us = newCh1Us.coerceIn(1000, 2000)
        ch2Us = newCh2Us.coerceIn(1000, 2000)
    }

    fun setBattery(chemistry: BatteryChemistry) {
        if (battery == chemistry) return
        battery = chemistry
        vminVolts = 11.8f * voltageScale
        _telemetry.update { it.copy(vbatVolts = 12.4f * voltageScale, vminVolts = vminVolts) }
    }

    fun triggerSimulatedVoltageSag() {
        vminVolts = battery.critVolts - 0.3f
        _telemetry.update { it.copy(vbatVolts = 11.1f * voltageScale, vminVolts = vminVolts) }
        appendLog("SIM PWR: Terheléses feszültségesés szimulálva (VMIN = ${String.format(Locale.US, "%.1f", vminVolts)} V)")
    }

    fun triggerSimulatedFailSafe() {
        failSafeCount += 1
        ch1Us = 1500
        ch2Us = 1500
        d6Us = 1500
        d7Us = 1500
        directDriveActive = false
        testerActive = false
        _telemetry.update {
            it.copy(ch1Us = 1500, ch2Us = 1500, d6Us = 1500, d7Us = 1500, failSafeCount = failSafeCount)
        }
        appendLog("SIM FS: Futaba CH3 Fail-Safe esemény (#$failSafeCount)")
    }

    fun getCurrentD9Us(): Int = d9Us

    fun setCh3KillSwitch(active: Boolean) {
        ch3KillSwitch = active
        if (active) {
            d6Us = 1500
            d7Us = 1500
            d9Us = 1500
            appendLog("SIM CH3: Futaba Kill Switch AKTÍV (<1200 µs)")
        } else {
            appendLog("SIM CH3: Futaba Kill Switch feloldva (1500 µs)")
        }
    }

    fun toggleSimulatedVccFault(): Boolean {
        vccFaultActive = !vccFaultActive
        appendLog(
            if (vccFaultActive) "SIM PWR: 5,0V logikai sín túlfeszültség szimulálva (5,38 V)!"
            else "SIM PWR: 5,0V logikai sín visszaállítva (4,98 V)"
        )
        return vccFaultActive
    }

    fun stepSimulation(dtSeconds: Float) {
        val (targetD6, targetD7) = when {
            estopActive || ch3KillSwitch -> 1500 to 1500
            directDriveActive -> directD6Us to directD7Us
            testerActive && (testerTarget == 0 || testerTarget == 1 || testerTarget == 2) -> {
                val left = if (testerTarget == 0 || testerTarget == 1) testerUs else 1500
                val right = if (testerTarget == 0 || testerTarget == 2) testerUs else 1500
                left to right
            }
            else -> {
                val out = TankMixer.computeTargetEscOutputs(ch1Us, ch2Us, tuning, estopActive)
                out.targetD6Us to out.targetD7Us
            }
        }

        d6Us = TankMixer.stepSlewRate(d6Us, targetD6, tuning.slewRatePct, dtSeconds)
        d7Us = TankMixer.stepSlewRate(d7Us, targetD7, tuning.slewRatePct, dtSeconds)

        val load = (abs(d6Us - 1500) + abs(d7Us - 1500)) / 1000f
        val vbat = (12.4f - load * 1.4f - if (tuning.slewRatePct > 75 && load > 0.6f) 1.6f else 0f) * voltageScale
            .coerceAtLeast(8.8f)
        if (vbat < vminVolts) {
            vminVolts = vbat
        }

        _telemetry.value = TelemetrySnapshot(
            ch1Us = ch1Us,
            ch2Us = ch2Us,
            ch3Us = if (estopActive || ch3KillSwitch) 1000 else 1500,
            ch4Us = 1500,
            d6Us = d6Us,
            d7Us = d7Us,
            vbatVolts = vbat,
            vminVolts = vminVolts,
            slewRatePct = tuning.slewRatePct,
            benediniPos = benediniPos,
            failSafeCount = failSafeCount,
            vccVolts = if (vccFaultActive) 5.38f else 4.98f,
            mcuTempC = 32 + (load * 4f).toInt(),
            rxHz = 50,
            estopActive = estopActive
        )
    }

    override suspend fun connect(deviceAddress: String?): Result<Unit> {
        startLoop()
        _health.update { it.copy(status = ConnectionStatus.CONNECTED, lastError = null) }
        return Result.success(Unit)
    }

    override suspend fun disconnect() {
        loopJob?.cancel()
        loopJob = null
    }

    override suspend fun sendFrame(frame: ByteArray): Result<Unit> {
        if (frame.size < 4) return Result.failure(IllegalArgumentException("Érvénytelen kerethossz"))
        val b1 = frame[1].toInt() and 0xFF
        when {
            frame.size == 10 && b1 < 200 -> decodeAndApplyTuning(frame)
            frame.size == 7 && b1 == ProtocolConstants.CMD_TESTER_ID -> decodeTester(frame)
            frame.size == 5 && b1 == ProtocolConstants.CMD_BENEDINI_ID -> {
                benediniPos = (frame[2].toInt() and 0xFF).coerceIn(1, 12)
            }
            frame.size == 4 && b1 == ProtocolConstants.CMD_SYSTEM_ID -> {
                when (frame[2].toInt() and 0xFF) {
                    SystemCommand.ACTIVATE_ESTOP.code -> {
                        estopActive = true
                        testerActive = false
                        directDriveActive = false
                        d6Us = 1500
                        d7Us = 1500
                        d9Us = 1500
                    }
                    SystemCommand.RELEASE_ESTOP.code -> estopActive = false
                    SystemCommand.RESET_VMIN.code -> vminVolts = _telemetry.value.vbatVolts
                }
            }
            frame.size == 6 && b1 == ProtocolConstants.CMD_DIRECT_DRIVE_ID -> {
                directDriveActive = true
                directD6Us = (frame[2].toInt() and 0xFF) * 10
                directD7Us = (frame[3].toInt() and 0xFF) * 10
                d9Us = (frame[4].toInt() and 0xFF) * 10
            }
        }
        appendLog("SIM TX: ${frame.joinToString(",") { (it.toInt() and 0xFF).toString() }}")
        return Result.success(Unit)
    }

    override fun clearUartLog() {
        _uartLog.value = emptyList()
    }

    private fun decodeAndApplyTuning(frame: ByteArray) {
        val flags = frame[1].toInt() and 0xFF
        val aux = frame[8].toInt() and 0xFF
        tuning = TuningFrame(
            mixMode = if ((flags and 1) != 0) MixMode.SINGLE_STICK else MixMode.DUAL_STICK,
            swapCh1Ch2 = (flags and (1 shl 1)) != 0,
            revLeft = (flags and (1 shl 2)) != 0,
            revRight = (flags and (1 shl 3)) != 0,
            killSwitchActive = (flags and (1 shl 4)) != 0,
            ch1TrimUs = (frame[2].toInt() and 0xFF) - ProtocolConstants.TRIM_CENTER_BYTE,
            ch2TrimUs = (frame[3].toInt() and 0xFF) - ProtocolConstants.TRIM_CENTER_BYTE,
            deadbandUs = frame[4].toInt() and 0xFF,
            maxSpeedPct = frame[5].toInt() and 0xFF,
            mixRatioPct = frame[6].toInt() and 0xFF,
            slewRatePct = frame[7].toInt() and 0xFF,
            auxCh3 = if ((aux and 0x0F) == 1) AuxCh3Mode.FAILSAFE_ARM else AuxCh3Mode.KILL_SWITCH,
            auxCh4 = if (((aux ushr 4) and 0x0F) == 1) AuxCh4Mode.TURRET_SPINDLE_D9 else AuxCh4Mode.TBS5_SOUND_TRIGGER
        )
    }

    private fun decodeTester(frame: ByteArray) {
        val mode = frame[2].toInt() and 0xFF
        testerTarget = frame[3].toInt() and 0xFF
        testerUs = (frame[4].toInt() and 0xFF) * 10
        testerActive = mode != 0 && !estopActive
        if (testerActive && testerTarget == 4) {
            d9Us = testerUs
        } else if (!testerActive) {
            directDriveActive = false
        }
    }

    private fun appendLog(line: String) {
        _uartLog.update { (it + line).takeLast(60) }
    }
}
