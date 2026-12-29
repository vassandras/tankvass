package hu.maus145.dashboard.domain

import kotlin.math.roundToInt

enum class BatteryChemistry(
    val displayName: String,
    val emptyVolts: Float,
    val fullVolts: Float,
    val warnVolts: Float = 10.5f,
    val critVolts: Float = 9.5f
) {
    LIPO_2S("2S LiPo (7,4 V)", 6.4f, 8.4f, warnVolts = 7.0f, critVolts = 6.4f),
    LIPO_3S("3S LiPo (11,1 V)", 9.6f, 12.6f),
    PB_12V("12 V Pb / Zselés", 10.5f, 12.8f),
    NIMH_10S("10S NiMH (12,0 V)", 10.0f, 14.0f)
}

enum class VminAlarmLevel {
    /** Nincs mérés: a vezérlő USB-ről megy, vagy nem küldi. */
    NO_DATA,
    OK,

    /** A mért feszültség magasabb, mint amit a beállított akku leadhat: a riasztás nem védene. */
    WRONG_BATTERY,
    WARNING,
    CRITICAL
}

object BatteryEstimator {
    const val VCAL_MIN: Float = 0.85f
    const val VCAL_MAX: Float = 1.15f

    fun applyCalibration(rawVolts: Float, vCalFactor: Float): Float {
        if (!rawVolts.isFinite()) return 0f
        val factor = vCalFactor.coerceIn(VCAL_MIN, VCAL_MAX)
        return (rawVolts * factor).coerceAtLeast(0f)
    }

    fun estimatePercent(volts: Float, chemistry: BatteryChemistry): Int {
        if (!volts.isFinite()) return 0
        val span = chemistry.fullVolts - chemistry.emptyVolts
        if (span <= 0f) return 0
        val ratio = ((volts - chemistry.emptyVolts) / span).coerceIn(0f, 1f)
        return (ratio * 100f).roundToInt()
    }

    fun evaluateVminAlarm(vminVolts: Float, chemistry: BatteryChemistry): VminAlarmLevel {
        if (!vminVolts.isFinite()) return VminAlarmLevel.CRITICAL
        return when {
            vminVolts <= 0f -> VminAlarmLevel.NO_DATA
            vminVolts < chemistry.critVolts -> VminAlarmLevel.CRITICAL
            vminVolts < chemistry.warnVolts -> VminAlarmLevel.WARNING
            vminVolts > chemistry.fullVolts * 1.05f -> VminAlarmLevel.WRONG_BATTERY
            else -> VminAlarmLevel.OK
        }
    }
}
