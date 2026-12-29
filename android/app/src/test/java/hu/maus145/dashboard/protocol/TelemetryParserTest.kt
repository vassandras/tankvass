package hu.maus145.dashboard.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TelemetryParserTest {

    @Test
    fun parseLine_validTelemetryLine() {
        val snap = TelemetryParser.parseLine(
            "  T:1500,1502,1000,2000;M:1540,1460;V:12.4;VMIN:11.8;S:25;B:3;FS:1  "
        )
        assertNotNull(snap)
        assertEquals(1500, snap!!.ch1Us)
        assertEquals(1502, snap.ch2Us)
        assertEquals(1000, snap.ch3Us)
        assertEquals(2000, snap.ch4Us)
        assertEquals(1540, snap.d6Us)
        assertEquals(1460, snap.d7Us)
        assertEquals(12.4f, snap.vbatVolts, 0.01f)
        assertEquals(11.8f, snap.vminVolts, 0.01f)
        assertEquals(25, snap.slewRatePct)
        assertEquals(3, snap.benediniPos)
        assertEquals(1, snap.failSafeCount)
        assertNull(snap.driveOn)
        assertEquals(false, snap.brownout)
    }

    @Test
    fun parseLine_extendedTelemetryFields() {
        val snap = TelemetryParser.parseLine(
            "T:1500,1500,1500,1500;M:1500,1500;V:12.3;VMIN:11.9;S:25;B:1;FS:0;D:0;BO:1;TMP:34;HZ:50"
        )
        assertNotNull(snap)
        assertEquals(false, snap!!.driveOn)
        assertEquals(true, snap.brownout)
        assertEquals(34, snap.mcuTempC)
        assertEquals(50, snap.rxHz)
    }

    @Test
    fun parseLine_estopAcknowledgement() {
        val base = "T:1500,1500,1500,1500;M:1500,1500;V:12.3;VMIN:11.9;S:25;B:1;FS:0"
        assertNull(TelemetryParser.parseLine(base)!!.estopActive)
        assertEquals(true, TelemetryParser.parseLine("$base;E:1")!!.estopActive)
        assertEquals(false, TelemetryParser.parseLine("$base;E:0")!!.estopActive)
    }

    @Test
    fun parseLine_driveSensorsAndStopReason() {
        val base = "T:1500,1500,1500,1500;M:1500,1500;V:7.9;VMIN:7.4;S:25;B:1;FS:1;E:1"
        val full = TelemetryParser.parseLine("$base;F:3;I:31.2,-;MT:48.5")!!
        assertEquals(StopReason.OVERCURRENT, full.stopReason)
        assertEquals(31.2f, full.leftAmps!!, 0.01f)
        assertNull(full.rightAmps)
        assertEquals(48.5f, full.driveTempC!!, 0.01f)

        val old = TelemetryParser.parseLine(base)!!
        assertNull(old.stopReason)
        assertNull(TelemetryParser.parseLine("$base;D:-")!!.driveOn)
        assertNull(old.leftAmps)
        assertNull(old.driveTempC)
        assertNull(TelemetryParser.parseLine("$base;F:0")!!.stopReason)
    }

    @Test
    fun parseLine_rejectsMalformedOrPartialLinesWithoutThrowing() {
        assertNull(TelemetryParser.parseLine(""))
        assertNull(TelemetryParser.parseLine("T:1500,1500;M:1500,1500;V:12.4"))
        assertNull(TelemetryParser.parseLine("GARBAGE_NOISE_9600"))
        assertNull(TelemetryParser.parseLine("T:1500,abc,1000,2000;M:1500,1500;V:12.4;VMIN:11.8;S:2;B:3;FS:0"))
        assertNull(TelemetryParser.parseLine("T:1500,1500,1000,2000;M:1500,1500;V:NaN;VMIN:11.8;S:2;B:3;FS:0"))
    }
}
