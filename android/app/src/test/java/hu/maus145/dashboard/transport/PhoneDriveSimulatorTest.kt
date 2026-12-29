package hu.maus145.dashboard.transport

import hu.maus145.dashboard.domain.PhoneSticks
import hu.maus145.dashboard.protocol.MausProtocol
import hu.maus145.dashboard.protocol.SystemCommand
import hu.maus145.dashboard.protocol.TuningFrame
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Botkormány → 203-as keret → szimulátor → telemetria, a teljes út bájtszinten. */
class PhoneDriveSimulatorTest {

    private val tuning = TuningFrame(maxSpeedPct = 35)

    private suspend fun SimulatorTankTransport.drive(sticks: PhoneSticks, seconds: Float) {
        sendFrame(MausProtocol.encodeDirectDrive(sticks.toFrame(tuning)))
        repeat((seconds / 0.016f).toInt()) { stepSimulation(0.016f) }
    }

    @Test
    fun stickDrivesBothTracksWithinTheSpeedLimitAndReleaseStops() = runTest {
        val sim = SimulatorTankTransport(TestScope(), autoStartLoop = false)

        sim.drive(PhoneSticks(throttle = 1f), 3f)
        assertEquals(1670, sim.telemetry.value.d6Us)
        assertEquals(1670, sim.telemetry.value.d7Us)

        sim.drive(PhoneSticks(steer = 1f, throttle = 1f), 3f)
        assertTrue(sim.telemetry.value.d6Us > sim.telemetry.value.d7Us)

        sim.drive(PhoneSticks(), 3f)
        assertEquals(1500, sim.telemetry.value.d6Us)
        assertEquals(1500, sim.telemetry.value.d7Us)
    }

    @Test
    fun mainSwitchOffStopsTheTracksButStillShowsTheBattery() = runTest {
        val sim = SimulatorTankTransport(TestScope(), autoStartLoop = false)
        sim.drive(PhoneSticks(throttle = 1f), 3f)

        sim.toggleSimulatedDrivePower()
        sim.drive(PhoneSticks(throttle = 1f), 0.1f)
        assertEquals(false, sim.telemetry.value.driveOn)
        assertEquals(1500, sim.telemetry.value.d6Us)
        assertTrue(sim.telemetry.value.vbatVolts > 12f)

        // Visszakapcsolva a kitolva tartott kar nem indíthatja el
        sim.toggleSimulatedDrivePower()
        sim.drive(PhoneSticks(throttle = 1f), 1f)
        assertEquals(1500, sim.telemetry.value.d6Us)
        sim.drive(PhoneSticks(), 0.1f)
        sim.drive(PhoneSticks(throttle = 1f), 3f)
        assertEquals(1670, sim.telemetry.value.d6Us)
    }

    @Test
    fun estopStopsAtOnceAndIgnoresTheHeldStick() = runTest {
        val sim = SimulatorTankTransport(TestScope(), autoStartLoop = false)
        sim.drive(PhoneSticks(throttle = 1f, turret = 1f), 3f)
        assertTrue(sim.telemetry.value.turretDeg != 0f)

        sim.sendFrame(MausProtocol.encodeSystem(SystemCommand.ACTIVATE_ESTOP))
        sim.drive(PhoneSticks(throttle = 1f, turret = 1f), 0.1f)

        assertEquals(1500, sim.telemetry.value.d6Us)
        assertEquals(1500, sim.telemetry.value.d7Us)
        assertEquals(1500, sim.getCurrentD9Us())
    }
}
