package hu.maus145.dashboard.domain

import kotlin.math.roundToInt

enum class BatteryChemistry(
    val displayName: String,
    val emptyVolts: Float,
    val fullVolts: Float
) {
    LIPO_3S("3S LiPo (11,1 V)", 9.6f, 12.6f),
    PB_12V("12 V Pb / Zselés", 10.5f, 12.8f),
    NIMH_10S("10S NiMH (12,0 V)", 10.0f, 14.0f)
}

enum class VminAlarmLevel {
    OK,
    WARNING_UNDER_10_5,
    CRITICAL_UNDER_9_5
}

object BatteryEstimator {
    const val VCAL_MIN: Float = 0.85f
    const val VCAL_MAX: Float = 1.15f
    const val WARN_THRESHOLD_V: Float = 10.5f
    const val CRIT_THRESHOLD_V: Float = 9.5f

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

    fun evaluateVminAlarm(vminVolts: Float): VminAlarmLevel {
        if (!vminVolts.isFinite()) return VminAlarmLevel.CRITICAL_UNDER_9_5
        return when {
            vminVolts < CRIT_THRESHOLD_V -> VminAlarmLevel.CRITICAL_UNDER_9_5
            vminVolts < WARN_THRESHOLD_V -> VminAlarmLevel.WARNING_UNDER_10_5
            else -> VminAlarmLevel.OK
        }
    }
}
