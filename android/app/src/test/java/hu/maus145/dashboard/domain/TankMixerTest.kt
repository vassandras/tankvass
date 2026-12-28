package hu.maus145.dashboard.domain

import hu.maus145.dashboard.protocol.MixMode
import hu.maus145.dashboard.protocol.TuningFrame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TankMixerTest {

    @Test
    fun computeTargetEscOutputs_respectsDeadbandMaxSpeedAndReverse() {
        val tuning = TuningFrame(
            mixMode = MixMode.SINGLE_STICK,
            deadbandUs = 25,
            maxSpeedPct = 50,
            mixRatioPct = 100,
            revLeft = true,
            revRight = false
        )

        // Holtsávon belül maradjon 1500
        val dead = TankMixer.computeTargetEscOutputs(1520, 1480, tuning, estopActive = false)
        assertEquals(1500, dead.targetD6Us)
        assertEquals(1500, dead.targetD7Us)

        // Teljes előre (2000) 50%-os korláttal -> +250, bal fordítva (-250 = 1250), jobb (+250 = 1750)
        val fwd = TankMixer.computeTargetEscOutputs(2000, 1500, tuning, estopActive = false)
        assertEquals(1250, fwd.targetD6Us)
        assertEquals(1750, fwd.targetD7Us)
    }

    @Test
    fun computeTargetEscOutputs_estopForcesNeutral() {
        val tuning = TuningFrame(maxSpeedPct = 100)
        val stopped = TankMixer.computeTargetEscOutputs(2000, 2000, tuning, estopActive = true)
        assertEquals(1500, stopped.targetD6Us)
        assertEquals(1500, stopped.targetD7Us)
    }

    @Test
    fun stepSlewRate_rampsSmoothly() {
        val next = TankMixer.stepSlewRate(
            currentUs = 1500,
            targetUs = 2000,
            slewRatePct = 20,
            dtSeconds = 0.02f
        )
        assertTrue(next in 1501..1550)
    }
}
