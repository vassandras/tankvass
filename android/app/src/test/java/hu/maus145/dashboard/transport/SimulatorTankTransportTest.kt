package hu.maus145.dashboard.transport

import hu.maus145.dashboard.protocol.Ek2Mode
import hu.maus145.dashboard.protocol.Ek2Target
import hu.maus145.dashboard.protocol.Ek2TesterFrame
import hu.maus145.dashboard.protocol.MausProtocol
import hu.maus145.dashboard.protocol.SystemCommand
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SimulatorTankTransportTest {

    @Test
    fun estopResetsOutputsAndD9ToNeutral() = runTest {
        val sim = SimulatorTankTransport(TestScope(), autoStartLoop = false)
        sim.sendFrame(
            MausProtocol.encodeEk2Tester(
                Ek2TesterFrame(
                    mode = Ek2Mode.MANUAL,
                    target = Ek2Target.D9_TURRET_SPINDLE,
                    pulseX10Us = 158
                ),
                d9SafeClamp = true
            )
        )
        assertEquals(1580, sim.getCurrentD9Us())

        sim.sendFrame(MausProtocol.encodeSystem(SystemCommand.ACTIVATE_ESTOP))
        sim.stepSimulation(0.016f)

        assertEquals(1500, sim.getCurrentD9Us())
        assertEquals(1500, sim.telemetry.value.d6Us)
        assertEquals(1500, sim.telemetry.value.d7Us)
    }

    @Test
    fun voltageSagAndResetVminWork() = runTest {
        val sim = SimulatorTankTransport(TestScope(), autoStartLoop = false)
        sim.triggerSimulatedVoltageSag()
        assertTrue(sim.telemetry.value.vminVolts < 9.5f)

        sim.sendFrame(MausProtocol.encodeSystem(SystemCommand.RESET_VMIN))
        sim.stepSimulation(0.016f)
        assertTrue(sim.telemetry.value.vminVolts >= 11.0f)
    }
}
