package hu.maus145.dashboard.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MausProtocolTest {

    @Test
    fun encodeTuning_validFrameAndClamping() {
        val bytes = MausProtocol.encodeTuning(
            TuningFrame(
                mixMode = MixMode.SINGLE_STICK,
                swapCh1Ch2 = true,
                revLeft = false,
                revRight = true,
                killSwitchActive = false,
                ch1TrimUs = -200, // clamp -> -100 -> 27
                ch2TrimUs = 250,  // clamp -> +100 -> 227
                deadbandUs = 99,  // clamp -> 50
                maxSpeedPct = 5,  // clamp -> 20
                mixRatioPct = 150,// clamp -> 100
                slewRatePct = 0,  // clamp -> 1
                auxCh3 = AuxCh3Mode.FAILSAFE_ARM,
                auxCh4 = AuxCh4Mode.TURRET_SPINDLE_D9
            )
        )

        assertEquals(10, bytes.size)
        assertTrue(MausProtocol.hasValidFraming(bytes))
        assertEquals(255, bytes[0].toInt() and 0xFF)
        assertEquals(0b0000_1011, bytes[1].toInt() and 0xFF)
        assertEquals(27, bytes[2].toInt() and 0xFF)
        assertEquals(227, bytes[3].toInt() and 0xFF)
        assertEquals(50, bytes[4].toInt() and 0xFF)
        assertEquals(20, bytes[5].toInt() and 0xFF)
        assertEquals(100, bytes[6].toInt() and 0xFF)
        assertEquals(1, bytes[7].toInt() and 0xFF)
        assertEquals(0x11, bytes[8].toInt() and 0xFF)
        assertEquals(254, bytes[9].toInt() and 0xFF)
    }

    @Test
    fun encodeEk2Tester_enforcesD9SafeClampAndBlocksAutoSweep() {
        val blockedSweep = MausProtocol.encodeEk2Tester(
            Ek2TesterFrame(
                mode = Ek2Mode.TO_SWEEP,
                target = Ek2Target.D9_TURRET_SPINDLE,
                pulseX10Us = 210,
                sweepSpeed = 80
            ),
            d9SafeClamp = true
        )
        assertEquals(7, blockedSweep.size)
        assertTrue(MausProtocol.hasValidFraming(blockedSweep))
        assertEquals(Ek2Mode.NEUTRAL.code, blockedSweep[2].toInt() and 0xFF)
        assertEquals(150, blockedSweep[4].toInt() and 0xFF)

        val clampedManual = MausProtocol.encodeEk2Tester(
            Ek2TesterFrame(
                mode = Ek2Mode.MANUAL,
                target = Ek2Target.D9_TURRET_SPINDLE,
                pulseX10Us = 90,
                sweepSpeed = 50
            ),
            d9SafeClamp = true
        )
        assertEquals(Ek2Mode.MANUAL.code, clampedManual[2].toInt() and 0xFF)
        assertEquals(140, clampedManual[4].toInt() and 0xFF)
    }

    @Test
    fun encodeBenedini_clampsEncoderPosition() {
        val bytes = MausProtocol.encodeBenedini(
            BenediniFrame(encoderPos = 99, action = BenediniAction.TRIGGER)
        )
        assertEquals(5, bytes.size)
        assertTrue(MausProtocol.hasValidFraming(bytes))
        assertEquals(201, bytes[1].toInt() and 0xFF)
        assertEquals(12, bytes[2].toInt() and 0xFF)
        assertEquals(1, bytes[3].toInt() and 0xFF)
    }

    @Test
    fun encodeSystem_andDirectDrive_validFraming() {
        val estop = MausProtocol.encodeSystem(SystemCommand.ACTIVATE_ESTOP)
        assertEquals(4, estop.size)
        assertTrue(MausProtocol.hasValidFraming(estop))
        assertEquals(202, estop[1].toInt() and 0xFF)
        assertEquals(1, estop[2].toInt() and 0xFF)

        val direct = MausProtocol.encodeDirectDrive(
            DirectDriveFrame(d6X10Us = 50, d7X10Us = 250, d9X10Us = 200),
            d9SafeClamp = true
        )
        assertEquals(6, direct.size)
        assertTrue(MausProtocol.hasValidFraming(direct))
        assertEquals(80, direct[2].toInt() and 0xFF)
        assertEquals(220, direct[3].toInt() and 0xFF)
        assertEquals(160, direct[4].toInt() and 0xFF)
    }

    @Test
    fun hasValidFraming_rejectsPayloadCollisionWith254Or255() {
        val badFrame = byteArrayOf(255.toByte(), 254.toByte(), 10, 254.toByte())
        assertFalse(MausProtocol.hasValidFraming(badFrame))
    }
}
