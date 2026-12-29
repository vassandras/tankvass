package hu.maus145.dashboard.domain

import kotlin.math.roundToInt

/** A tank egyetlen akkuja. */
object TankBattery {
    const val NAME = "3S LiPo (11,1 V)"
    const val EMPTY_VOLTS = 9.6f
    const val FULL_VOLTS = 12.6f
    const val WARN_VOLTS = 10.5f
    const val CRITICAL_VOLTS = 9.5f
}

enum class VminAlarmLevel {
    /** Nincs mérés: a vezérlő USB-ről megy, vagy nem küldi. */
    NO_DATA,
    OK,

    /** Magasabb, mint amit egy 3S akku leadhat: más akku van bekötve, vagy rossz a mérés. */
    TOO_HIGH,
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

    fun estimatePercent(volts: Float): Int {
        if (!volts.isFinite()) return 0
        val ratio = ((volts - TankBattery.EMPTY_VOLTS) / (TankBattery.FULL_VOLTS - TankBattery.EMPTY_VOLTS)).coerceIn(0f, 1f)
        return (ratio * 100f).roundToInt()
    }

    fun evaluateVminAlarm(vminVolts: Float): VminAlarmLevel {
        if (!vminVolts.isFinite()) return VminAlarmLevel.CRITICAL
        return when {
            vminVolts <= 0f -> VminAlarmLevel.NO_DATA
            vminVolts < TankBattery.CRITICAL_VOLTS -> VminAlarmLevel.CRITICAL
            vminVolts < TankBattery.WARN_VOLTS -> VminAlarmLevel.WARNING
            vminVolts > TankBattery.FULL_VOLTS * 1.05f -> VminAlarmLevel.TOO_HIGH
            else -> VminAlarmLevel.OK
        }
    }
}
