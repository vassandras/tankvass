package hu.maus145.dashboard.data

import hu.maus145.dashboard.protocol.TuningFrame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DrivingProfilesTest {

    private val tank = PersistedAppSettings(activeTuning = TuningFrame(revLeft = true, ch2TrimUs = 12))

    @Test
    fun profileChangeKeepsMotorDirectionAndStraightRunning() {
        val outdoor = tank.withProfile(DrivingProfileId.OUTDOOR)
        assertEquals(ProfilePresets.OUTDOOR, outdoor.activeTuning.feel)
        assertEquals(true, outdoor.activeTuning.revLeft)
        assertEquals(12, outdoor.activeTuning.ch2TrimUs)
    }

    @Test
    fun changedDrivingFeelIsSavedAsCustomAndComesBack() {
        val edited = tank.withTuning(tank.activeTuning.copy(maxSpeedPct = 48))
        assertEquals(DrivingProfileId.CUSTOM, edited.activeProfile)
        val back = edited.withProfile(DrivingProfileId.INDOOR).withProfile(DrivingProfileId.CUSTOM)
        assertEquals(48, back.activeTuning.maxSpeedPct)
    }

    @Test
    fun tankSettingDoesNotSwitchProfile() {
        val edited = tank.withTuning(tank.activeTuning.copy(ch2TrimUs = -20, revRight = true))
        assertEquals(DrivingProfileId.INDOOR, edited.activeProfile)
        assertNull(edited.customProfile)
        assertEquals(-20, edited.activeTuning.ch2TrimUs)
    }

    @Test
    fun firstCustomChoiceStartsFromCurrentValues() {
        val custom = tank.withProfile(DrivingProfileId.OUTDOOR).withProfile(DrivingProfileId.CUSTOM)
        assertEquals(ProfilePresets.OUTDOOR, custom.customProfile)
    }
}
