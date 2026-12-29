package hu.maus145.dashboard.protocol

/**
 * Kanonikus protokoll-konstansok a Panzer VIII Maus „145” v6.docx SSOT és D7/D17 alapján.
 * Minden parancskeret 255-tel kezdődik és 254-gyel zárul; payload bájt kizárólag 0..253 lehet.
 */
object ProtocolConstants {
    const val START_BYTE: Int = 255
    const val END_BYTE: Int = 254
    const val MAX_PAYLOAD_BYTE: Int = 253

    const val CMD_TESTER_ID: Int = 200
    const val CMD_BENEDINI_ID: Int = 201
    const val CMD_SYSTEM_ID: Int = 202
    const val CMD_DIRECT_DRIVE_ID: Int = 203

    const val TRIM_CENTER_BYTE: Int = 127
    const val TRIM_MIN_US: Int = -100
    const val TRIM_MAX_US: Int = 100

    const val DEADBAND_MIN: Int = 0
    const val DEADBAND_MAX: Int = 50
    const val MAX_SPD_MIN: Int = 20
    /** A firmware kimeneti plafonja (`config.h`, OUTPUT_CEILING_PCT): e fölött az érték hatástalan lenne. */
    const val MAX_SPD_MAX: Int = 60
    const val MIX_RATIO_MIN: Int = 20
    const val MIX_RATIO_MAX: Int = 100
    const val SLEW_RATE_MIN: Int = 1
    const val SLEW_RATE_MAX: Int = 100

    const val PULSE_X10_MIN: Int = 80
    const val PULSE_X10_NEUTRAL: Int = 150
    const val PULSE_X10_MAX: Int = 220

    const val D9_SAFE_X10_MIN: Int = 140
    const val D9_SAFE_X10_MAX: Int = 160

    const val SWEEP_SPD_MIN: Int = 1
    const val SWEEP_SPD_MAX: Int = 100

    const val ENCODER_POS_MIN: Int = 1
    const val ENCODER_POS_MAX: Int = 12
}

enum class MixMode {
    SINGLE_STICK,
    DUAL_STICK
}

enum class AuxCh3Mode(val nibble: Int) {
    KILL_SWITCH(0),
    FAILSAFE_ARM(1)
}

enum class AuxCh4Mode(val nibble: Int) {
    TBS5_SOUND_TRIGGER(0),
    TURRET_SPINDLE_D9(1)
}

enum class Ek2Mode(val code: Int) {
    OFF(0),
    NEUTRAL(1),
    MANUAL(2),
    TO_SWEEP(3)
}

enum class Ek2Target(val code: Int) {
    ALL(0),
    D6_LEFT_ESC(1),
    D7_RIGHT_ESC(2),
    D8_TBS5(3),
    D9_TURRET_SPINDLE(4)
}

enum class BenediniAction(val code: Int) {
    STOP_RELEASE(0),
    TRIGGER(1),
    HOLD_START(2),
    TEACH_NEUTRAL(10),
    TEACH_NEXT_STEP(11),
    TEACH_SKIP_SOUND(12),
    READJUSTMENT(13),
    PROG_PULSE_D12(14)
}

enum class SystemCommand(val code: Int) {
    RELEASE_ESTOP(0),
    ACTIVATE_ESTOP(1),
    RESET_VMIN(2),
    HEARTBEAT(3)
}

data class TuningFrame(
    val mixMode: MixMode = MixMode.SINGLE_STICK,
    val swapCh1Ch2: Boolean = false,
    val revLeft: Boolean = false,
    val revRight: Boolean = false,
    val killSwitchActive: Boolean = false,
    val ch1TrimUs: Int = 0,
    val ch2TrimUs: Int = 0,
    val deadbandUs: Int = 25,
    val maxSpeedPct: Int = 35,
    val mixRatioPct: Int = 65,
    val slewRatePct: Int = 25,
    val auxCh3: AuxCh3Mode = AuxCh3Mode.KILL_SWITCH,
    val auxCh4: AuxCh4Mode = AuxCh4Mode.TBS5_SOUND_TRIGGER
)

data class Ek2TesterFrame(
    val mode: Ek2Mode = Ek2Mode.OFF,
    val target: Ek2Target = Ek2Target.ALL,
    val pulseX10Us: Int = ProtocolConstants.PULSE_X10_NEUTRAL,
    val sweepSpeed: Int = 40
)

data class BenediniFrame(
    val encoderPos: Int,
    val action: BenediniAction
)

data class DirectDriveFrame(
    val d6X10Us: Int = ProtocolConstants.PULSE_X10_NEUTRAL,
    val d7X10Us: Int = ProtocolConstants.PULSE_X10_NEUTRAL,
    val d9X10Us: Int = ProtocolConstants.PULSE_X10_NEUTRAL
)

data class TelemetrySnapshot(
    val ch1Us: Int,
    val ch2Us: Int,
    val ch3Us: Int,
    val ch4Us: Int,
    val d6Us: Int,
    val d7Us: Int,
    val vbatVolts: Float,
    val vminVolts: Float,
    val slewRatePct: Int,
    val benediniPos: Int,
    val failSafeCount: Int,
    /** Kap-e áramot a hajtás a főkapcsoló után; `null`, ha nincs mérés. */
    val driveOn: Boolean? = null,
    /** A vezérlő feszültségesés miatt indult újra; a VMIN nullázása nyugtázza. */
    val brownout: Boolean = false,
    val mcuTempC: Int = 31,
    val rxHz: Int = 50,
    /** Vezérlő oldali VÉSZSTOP visszaigazolás (`E:`); `null`, ha a firmware nem küldi. */
    val estopActive: Boolean? = null,
    val stopReason: StopReason? = null,
    /** Oldalankénti áram és a legmelegebb hajtásszenzor; `null`, ha nincs mérés. */
    val leftAmps: Float? = null,
    val rightAmps: Float? = null,
    val driveTempC: Float? = null,
    /** Torony- és lövegszög; `null`, amíg nincs pozíciószenzor. */
    val turretDeg: Float? = null,
    val gunDeg: Float? = null
)

/** A firmware `F:` mezője (`control.h`, StopReason). */
enum class StopReason(val code: Int, val displayName: String) {
    LINK_LOST(1, "megszakadt a kapcsolat"),
    APP(2, "az appból leállítva"),
    OVERCURRENT(3, "túl nagy motoráram"),
    OVERHEAT(4, "túlmelegedett a hajtás"),
    CURRENT_SENSOR_LOST(5, "kiesett az árammérő")
}
