package hu.maus145.dashboard.domain

import hu.maus145.dashboard.protocol.MixMode
import hu.maus145.dashboard.protocol.TuningFrame
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

data class EscTargetOutputs(
    val targetD6Us: Int,
    val targetD7Us: Int
)

/**
 * Determinisztikus v6 differenciál-keverő és 3000 KV lágyindítási rámpa (SLEW_RATE).
 */
object TankMixer {
    const val NEUTRAL_US: Int = 1500
    const val MIN_PWM_US: Int = 1000
    const val MAX_PWM_US: Int = 2000

    fun applyDeadbandAndTrim(rawUs: Int, trimUs: Int, deadbandUs: Int): Int {
        var delta = rawUs - NEUTRAL_US
        if (abs(delta) <= deadbandUs) {
            delta = 0
        }
        return (NEUTRAL_US + delta + trimUs).coerceIn(MIN_PWM_US, MAX_PWM_US)
    }

    fun computeTargetEscOutputs(
        ch1Us: Int,
        ch2Us: Int,
        tuning: TuningFrame,
        estopActive: Boolean
    ): EscTargetOutputs {
        if (estopActive || tuning.killSwitchActive) {
            return EscTargetOutputs(NEUTRAL_US, NEUTRAL_US)
        }

        val effectiveCh1 = if (tuning.swapCh1Ch2) ch2Us else ch1Us
        val effectiveCh2 = if (tuning.swapCh1Ch2) ch1Us else ch2Us

        val throttleDelta = applyDeadbandAndTrim(
            rawUs = effectiveCh1,
            trimUs = tuning.ch1TrimUs,
            deadbandUs = tuning.deadbandUs
        ) - NEUTRAL_US

        val steerRawDelta = applyDeadbandAndTrim(
            rawUs = effectiveCh2,
            trimUs = tuning.ch2TrimUs,
            deadbandUs = tuning.deadbandUs
        ) - NEUTRAL_US

        var leftDelta: Float
        var rightDelta: Float

        if (tuning.mixMode == MixMode.SINGLE_STICK) {
            val steerScaled = steerRawDelta * (tuning.mixRatioPct / 100f)
            leftDelta = throttleDelta + steerScaled
            rightDelta = throttleDelta - steerScaled
        } else {
            leftDelta = throttleDelta.toFloat()
            rightDelta = steerRawDelta.toFloat()
        }

        val speedScale = tuning.maxSpeedPct.coerceIn(20, 100) / 100f
        leftDelta = leftDelta.coerceIn(-500f, 500f) * speedScale
        rightDelta = rightDelta.coerceIn(-500f, 500f) * speedScale

        if (tuning.revLeft) leftDelta = -leftDelta
        if (tuning.revRight) rightDelta = -rightDelta

        return EscTargetOutputs(
            targetD6Us = (NEUTRAL_US + leftDelta).roundToInt().coerceIn(MIN_PWM_US, MAX_PWM_US),
            targetD7Us = (NEUTRAL_US + rightDelta).roundToInt().coerceIn(MIN_PWM_US, MAX_PWM_US)
        )
    }

    fun stepSlewRate(
        currentUs: Int,
        targetUs: Int,
        slewRatePct: Int,
        dtSeconds: Float
    ): Int {
        if (dtSeconds <= 0f) return currentUs
        val clampedPct = slewRatePct.coerceIn(1, 100)
        val maxStepPerSec = 120f + (clampedPct / 100f) * 1800f
        val maxStep = maxStepPerSec * dtSeconds
        val diff = (targetUs - currentUs).toFloat()
        return if (abs(diff) <= maxStep) {
            targetUs
        } else {
            (currentUs + sign(diff) * maxStep).roundToInt()
        }
    }
}
