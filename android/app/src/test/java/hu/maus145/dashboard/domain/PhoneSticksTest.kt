package hu.maus145.dashboard.domain

import hu.maus145.dashboard.protocol.DirectDriveFrame
import hu.maus145.dashboard.protocol.MixMode
import hu.maus145.dashboard.protocol.TuningFrame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneSticksTest {
    private val tuning = TuningFrame(maxSpeedPct = 60, mixRatioPct = 65)

    @Test
    fun releasedSticksAreExactlyNeutralEvenWithTrim() {
        assertEquals(DirectDriveFrame(150, 150, 150), PhoneSticks().toFrame(tuning.copy(ch1TrimUs = 100, ch2TrimUs = -100)))
    }

    @Test
    fun forwardAndRightTurn() {
        assertEquals(DirectDriveFrame(180, 180, 150), PhoneSticks(throttle = 1f).toFrame(tuning))
        val right = PhoneSticks(steer = 1f).toFrame(tuning)
        assertTrue(right.d6X10Us > 150 && right.d7X10Us < 150)
    }

    @Test
    fun futabaOnlySettingsDoNotAffectThePhone() {
        val futaba = tuning.copy(swapCh1Ch2 = true, mixMode = MixMode.DUAL_STICK)
        assertEquals(PhoneSticks(0.3f, 0.8f).toFrame(tuning), PhoneSticks(0.3f, 0.8f).toFrame(futaba))
    }

    @Test
    fun turretStaysInsideTheProtectedRange() {
        assertEquals(160, PhoneSticks(turret = 5f).toFrame(tuning).d9X10Us)
        assertEquals(140, PhoneSticks(turret = -5f).toFrame(tuning).d9X10Us)
    }
}
