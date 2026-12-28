package hu.maus145.dashboard.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackRampTest {
    private fun TrackRamp.run(target: Int, seconds: Float) = repeat((seconds / 0.01f).toInt()) { step(target, 100, 0.01f) }

    @Test
    fun rampsAndStopsAtTheFirmwareCeiling() {
        val ramp = TrackRamp()
        assertTrue(ramp.step(2000, 25, 0.02f) in 1501..1520)
        ramp.run(2000, 3f)
        assertEquals(1800, ramp.us)
    }

    @Test
    fun reverseWaitsForTwoSecondsOfNeutral() {
        val ramp = TrackRamp()
        ramp.run(1800, 1f)
        ramp.run(1300, 1.9f)
        assertEquals(1500, ramp.us)
        ramp.run(1300, 0.6f)
        assertEquals(1300, ramp.us)
    }

    @Test
    fun reverseFromStandstillStartsAtOnce() {
        val ramp = TrackRamp()
        ramp.run(1300, 0.5f)
        assertEquals(1300, ramp.us)
    }
}
