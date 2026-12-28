package hu.maus145.dashboard.transport

import hu.maus145.dashboard.domain.BatteryChemistry
import hu.maus145.dashboard.domain.BatteryEstimator
import hu.maus145.dashboard.domain.VminAlarmLevel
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
        for (battery in BatteryChemistry.entries) {
            fun alarm() = BatteryEstimator.evaluateVminAlarm(sim.telemetry.value.vminVolts, battery)
            sim.setBattery(battery)
            sim.stepSimulation(0.016f)
            assertEquals(battery.name, VminAlarmLevel.OK, alarm())
            val volts = sim.telemetry.value.vbatVolts
            assertTrue("${battery.name}: $volts V", volts in battery.warnVolts..battery.fullVolts)

            sim.triggerSimulatedVoltageSag()
            assertEquals(battery.name, VminAlarmLevel.CRITICAL, alarm())

            sim.sendFrame(MausProtocol.encodeSystem(SystemCommand.RESET_VMIN))
            sim.stepSimulation(0.016f)
            assertEquals(battery.name, VminAlarmLevel.OK, alarm())
        }
    }
}
