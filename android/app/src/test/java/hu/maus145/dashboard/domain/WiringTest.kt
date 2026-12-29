package hu.maus145.dashboard.domain

import hu.maus145.dashboard.protocol.StopReason
import hu.maus145.dashboard.protocol.TelemetrySnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class WiringTest {

    private val firmwareConfig = File("../../firmware/tankvass_esp32/config.h").readText()

    private val live = TelemetrySnapshot(
        1500, 1500, 1500, 1500, 1500, 1500, 12.4f, 12.0f, 25, 1, 0, driveOn = true, leftAmps = 3f, rightAmps = 4f
    )

    private fun status(part: WiringPart, telemetry: TelemetrySnapshot? = live, alarm: VminAlarmLevel = VminAlarmLevel.OK) =
        wiringStatus(part, telemetry, telemetry?.vbatVolts ?: 0f, alarm)

    /** A `config.h` `pins` névterének minden lába, a tömb elemei `RC[0]` alakban. */
    private fun firmwarePins(): Map<String, Int> {
        val block = firmwareConfig.substringAfter("namespace pins {").substringBefore("\n}")
        return Regex("""constexpr int (\w+)(?:\[\d+])? = (?:\{([\d, ]+)}|(\d+));""").findAll(block).flatMap { match ->
            val (name, array, single) = match.destructured
            if (single.isNotEmpty()) listOf(name to single.toInt())
            else array.split(',').mapIndexed { index, gpio -> "$name[$index]" to gpio.trim().toInt() }
        }.toMap()
    }

    @Test
    fun boardPinsMatchTheFirmware() {
        val shown = BOARD_PINS.filter { it.firmwareName != null }.associate { it.firmwareName!! to it.gpio }
        assertEquals(firmwarePins(), shown)
        assertEquals("Egy láb csak egyszer szerepelhet", BOARD_PINS.size, BOARD_PINS.map { it.gpio }.toSet().size)
    }

    @Test
    fun pinsNamedOnTheDiagramMatchTheFirmware() {
        fun gpios(part: WiringPart) = Regex("""GPIO(\d+)""").findAll(part.details.joinToString()).map { it.groupValues[1].toInt() }.toList()
        val pins = firmwarePins()
        assertEquals(listOf(pins["BATTERY"]), gpios(WiringPart.BATTERY))
        assertEquals(listOf(pins["ESC_LEFT"]), gpios(WiringPart.LEFT_ESC))
        assertEquals(listOf(pins["ESC_RIGHT"]), gpios(WiringPart.RIGHT_ESC))
        assertEquals(listOf(pins["TURRET"], pins["SPINDLE"]), gpios(WiringPart.TURRET_AND_GUN))
    }

    @Test
    fun currentLimitMatchesTheFirmware() {
        val limit = Regex("""MAX_AMPS_PER_SIDE = ([\d.]+)f""").find(firmwareConfig)!!.groupValues[1].toFloat()
        assertEquals(limit, MAX_AMPS_PER_SIDE, 0f)
        assertEquals(WiringState.ALARM, status(WiringPart.LEFT_SHUNT, live.copy(leftAmps = 31f)).state)
        assertEquals(WiringState.POWERED, status(WiringPart.RIGHT_SHUNT, live.copy(leftAmps = 31f)).state)
    }

    @Test
    fun everythingIsUnknownWithoutConnection() {
        WiringPart.entries.forEach { assertEquals(it.name, WiringState.NO_DATA, status(it, telemetry = null).state) }
        PowerUpStep.entries.filter { it != PowerUpStep.LOGIC_ON }.forEach { assertNull(it.name, measuredStep(it, null)) }
    }

    @Test
    fun partsWithoutSensorAreNeverShownAsPowered() {
        val measured = setOf(
            WiringPart.BATTERY, WiringPart.CONTROLLER, WiringPart.MAIN_SWITCH,
            WiringPart.LEFT_SHUNT, WiringPart.RIGHT_SHUNT, WiringPart.LEFT_ESC, WiringPart.RIGHT_ESC
        )
        (WiringPart.entries - measured).forEach { assertEquals(it.name, WiringState.NO_DATA, status(it).state) }
        measured.forEach { assertEquals(it.name, WiringState.POWERED, status(it).state) }
        assertEquals(WiringState.NO_DATA, status(WiringPart.LEFT_SHUNT, live.copy(leftAmps = null)).state)
    }

    @Test
    fun motorWiresAreNeverShownAsLive() {
        val toMotors = WiringPart.LINKS.filter { it.to == WiringPart.LEFT_MOTOR || it.to == WiringPart.RIGHT_MOTOR }
        assertEquals(2, toMotors.size)
        assertTrue(toMotors.none { it.isLive(WiringState.POWERED) })
    }

    @Test
    fun mainSwitchOffCutsOnlyTheDrive() {
        val off = live.copy(driveOn = false, leftAmps = 0f, rightAmps = 0f)
        listOf(WiringPart.MAIN_SWITCH, WiringPart.LEFT_SHUNT, WiringPart.RIGHT_SHUNT, WiringPart.LEFT_ESC, WiringPart.RIGHT_ESC)
            .forEach { assertEquals(it.name, WiringState.OFF, status(it, off).state) }
        assertEquals(WiringState.POWERED, status(WiringPart.BATTERY, off).state)
        assertEquals(WiringState.POWERED, status(WiringPart.CONTROLLER, off).state)
        assertEquals(false, measuredStep(PowerUpStep.DRIVE_ON, off))
    }

    @Test
    fun batteryAndHeatAlarmsAreShown() {
        assertEquals(WiringState.ALARM, status(WiringPart.BATTERY, alarm = VminAlarmLevel.WARNING).state)
        assertEquals(WiringState.NO_DATA, status(WiringPart.BATTERY, alarm = VminAlarmLevel.NO_DATA).state)
        assertEquals(WiringState.ALARM, status(WiringPart.LEFT_ESC, live.copy(stopReason = StopReason.OVERHEAT)).state)
    }

    @Test
    fun everyPowerPathStartsAtTheBattery() {
        val powered = WiringPart.LINKS.filterNot { it.kind == LinkKind.SIGNAL }.associate { it.to to it.from }
        (WiringPart.entries - WiringPart.BATTERY - WiringPart.COMMON_MINUS).forEach { part ->
            assertTrue(part.name, generateSequence(part) { powered[it] }.contains(WiringPart.BATTERY))
        }
    }
}
