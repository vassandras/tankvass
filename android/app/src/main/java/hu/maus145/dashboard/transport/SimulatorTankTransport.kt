package hu.maus145.dashboard.transport

import hu.maus145.dashboard.domain.BatteryChemistry
import hu.maus145.dashboard.domain.TankMixer
import hu.maus145.dashboard.domain.TrackRamp
import hu.maus145.dashboard.protocol.AuxCh3Mode
import hu.maus145.dashboard.protocol.AuxCh4Mode
import hu.maus145.dashboard.protocol.MixMode
import hu.maus145.dashboard.protocol.ProtocolConstants
import hu.maus145.dashboard.protocol.StopReason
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
        TelemetrySnapshot(1500, 1500, 1500, 1500, 1500, 1500, 8.4f, 8.0f, 25, 1, 0)
    )
    override val telemetry: StateFlow<TelemetrySnapshot> = _telemetry.asStateFlow()

    private val _uartLog = MutableStateFlow<List<String>>(
        listOf("SIM: 60 FPS fizikai szimulátor aktív ")
    )
    override val uartLog: StateFlow<List<String>> = _uartLog.asStateFlow()

    private var tuning = TuningFrame()
    private var estopActive = false
    private var ch1Us = 1500
    private var ch2Us = 1500
    private val left = TrackRamp()
    private val right = TrackRamp()
    private var d9Us = 1500
    private var turretDeg = 0f
    private var gunDeg = 0f
    private var gunInput = 0f
    private var turretHoming = false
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

    /** A modell 3S akkura készült, más akkunál arányosan skáláz. */
    private val voltageScale: Float get() = battery.critVolts / BatteryChemistry.LIPO_3S.critVolts
    private var ch3KillSwitch = false
    private var driveOn = true
    private var awaitingNeutral = false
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
        stopTracks()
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
            stopTracks()
            appendLog("SIM CH3: Futaba Kill Switch AKTÍV (<1200 µs)")
        } else {
            appendLog("SIM CH3: Futaba Kill Switch feloldva (1500 µs)")
        }
    }

    /** Mint a firmware-ben: visszakapcsolás után csak semleges parancs után indul újra. */
    fun toggleSimulatedDrivePower(): Boolean {
        driveOn = !driveOn
        if (!driveOn) {
            stopTracks()
            awaitingNeutral = true
        }
        appendLog(if (driveOn) "SIM PWR: Hajtás főkapcsoló be" else "SIM PWR: Hajtás főkapcsoló ki")
        return driveOn
    }

    fun stepSimulation(dtSeconds: Float) {
        val (commandD6, commandD7) = when {
            estopActive || ch3KillSwitch || !driveOn -> 1500 to 1500
            directDriveActive -> directD6Us to directD7Us
            testerActive && (testerTarget == 0 || testerTarget == 1 || testerTarget == 2) -> {
                val l = if (testerTarget == 0 || testerTarget == 1) testerUs else 1500
                val r = if (testerTarget == 0 || testerTarget == 2) testerUs else 1500
                l to r
            }
            else -> {
                val out = TankMixer.computeTargetEscOutputs(ch1Us, ch2Us, tuning, estopActive)
                out.targetD6Us to out.targetD7Us
            }
        }

        if (driveOn && commandD6 == 1500 && commandD7 == 1500) awaitingNeutral = false
        val (targetD6, targetD7) = if (awaitingNeutral) 1500 to 1500 else commandD6 to commandD7

        val d6Us = left.step(targetD6, tuning.slewRatePct, dtSeconds)
        val d7Us = right.step(targetD7, tuning.slewRatePct, dtSeconds)
        stepTurret(dtSeconds)

        val load = (abs(d6Us - 1500) + abs(d7Us - 1500)) / 1000f
        val vbat = (12.4f - load * 1.4f - if (tuning.slewRatePct > 75 && load > 0.6f) 1.6f else 0f) * voltageScale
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
            driveOn = driveOn,
            mcuTempC = 32 + (load * 4f).toInt(),
            rxHz = 50,
            estopActive = estopActive,
            stopReason = if (estopActive) StopReason.APP else null,
            leftAmps = abs(d6Us - 1500) * 0.06f,
            rightAmps = abs(d7Us - 1500) * 0.06f,
            driveTempC = 31f + load * 10f,
            turretDeg = turretDeg,
            gunDeg = gunDeg
        )
    }

    private fun stepTurret(dtSeconds: Float) {
        if (estopActive || ch3KillSwitch || !driveOn) return
        gunDeg = (gunDeg + gunInput * 12f * dtSeconds).coerceIn(-5f, 15f)
        if (d9Us != 1500) turretHoming = false
        val step = if (turretHoming) {
            (-turretDeg).coerceIn(-60f * dtSeconds, 60f * dtSeconds)
        } else {
            (d9Us - 1500) / 100f * 50f * dtSeconds
        }
        turretDeg = (turretDeg + step + 540f).mod(360f) - 180f
        if (turretDeg == 0f) turretHoming = false
    }

    private fun stopTracks() {
        left.stop()
        right.stop()
        d9Us = 1500
        gunInput = 0f
        turretHoming = false
    }

    fun setGunInput(value: Float) {
        gunInput = value.coerceIn(-1f, 1f)
    }

    fun centerTurret() {
        turretHoming = !estopActive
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
                        stopTracks()
                    }
                    SystemCommand.RELEASE_ESTOP.code -> estopActive = false
                    SystemCommand.RESET_VMIN.code -> vminVolts = _telemetry.value.vbatVolts
                }
            }
            frame.size == 6 && b1 == ProtocolConstants.CMD_DIRECT_DRIVE_ID -> {
                if (estopActive) return Result.success(Unit)
                testerActive = false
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
            d9Us = 1500
        }
    }

    private fun appendLog(line: String) {
        _uartLog.update { (it + line).takeLast(60) }
    }
}
