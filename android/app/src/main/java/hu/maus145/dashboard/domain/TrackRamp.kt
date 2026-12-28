package hu.maus145.dashboard.domain

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

/**
 * Egy lánctalp gázrámpája, a firmware `control.h` Track osztályának párja: 60%-os plafon,
 * és előremenet után 2 s semleges a tolatás előtt.
 */
class TrackRamp {
    companion object {
        const val OUTPUT_CEILING_PCT = 60
        const val REVERSE_NEUTRAL_HOLD_S = 2f
        private const val NEUTRAL = TankMixer.NEUTRAL_US
        private const val MAX_THROW = 500 * OUTPUT_CEILING_PCT / 100
    }

    private var current = NEUTRAL.toFloat()
    private var sinceForwardS = Float.POSITIVE_INFINITY

    val us: Int get() = current.roundToInt()

    fun step(targetUs: Int, slewPct: Int, dtSeconds: Float): Int {
        sinceForwardS = if (current > NEUTRAL) 0f else sinceForwardS + dtSeconds
        val capped = targetUs.coerceIn(NEUTRAL - MAX_THROW, NEUTRAL + MAX_THROW)
        val goal = if (capped < NEUTRAL && sinceForwardS < REVERSE_NEUTRAL_HOLD_S) NEUTRAL else capped
        val maxStep = (120f + slewPct.coerceIn(1, 100) * 18f) * dtSeconds
        val diff = goal - current
        current = if (abs(diff) <= maxStep) goal.toFloat() else current + sign(diff) * maxStep
        return us
    }

    fun stop() {
        current = NEUTRAL.toFloat()
    }
}
