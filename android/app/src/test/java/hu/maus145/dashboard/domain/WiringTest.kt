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
        assertEquals((0..3).map { pins["RC[$it]"] }, gpios(WiringPart.RECEIVER))
        assertEquals(BOARD_PINS.filter { it.use.startsWith("PCM5102") }.map { it.gpio }, gpios(WiringPart.AUDIO_DAC))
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

    /** Az elem tápútja visszafelé az akkuig. */
    private fun powerPath(part: WiringPart): List<WiringPart> {
        val feeds = WiringPart.LINKS.filter { it.kind == LinkKind.POWER || it.kind == LinkKind.MOTOR_PHASE }
        assertEquals("Egy elemnek egy tápja van", feeds.size, feeds.map { it.to }.toSet().size)
        val source = feeds.associate { it.to to it.from }
        return generateSequence(part) { source[it] }.toList()
    }

    private fun linked(kind: LinkKind) = WiringPart.LINKS.filter { it.kind == kind }.map { it.from to it.to }.toSet()

    @Test
    fun everyPowerPathStartsAtTheBattery() {
        (WiringPart.entries - WiringPart.COMMON_MINUS).forEach { assertEquals(it.name, WiringPart.BATTERY, powerPath(it).last()) }
    }

    @Test
    fun everyFuseIsOnTheDiagramAndProtectsItsBranch() {
        val ratings = mapOf(
            WiringPart.MAIN_FUSE to "40 A", WiringPart.LOGIC_SWITCH to "5 A",
            WiringPart.AMPLIFIER_FUSE to "2 A", WiringPart.TURRET_FUSE to "10 A"
        )
        ratings.forEach { (fuse, rating) -> assertTrue(fuse.name, "biztosíték" in fuse.label && rating in fuse.label) }
        assertEquals(ratings.keys, WiringPart.entries.filter { "biztosíték" in it.label.lowercase() }.toSet())

        fun fuses(part: WiringPart) = powerPath(part).filter { it in ratings }
        assertEquals(listOf(WiringPart.AMPLIFIER_FUSE, WiringPart.LOGIC_SWITCH), fuses(WiringPart.AMPLIFIER))
        assertEquals(listOf(WiringPart.TURRET_FUSE, WiringPart.MAIN_FUSE), fuses(WiringPart.TURRET_AND_GUN))
        listOf(WiringPart.CONTROLLER, WiringPart.RECEIVER, WiringPart.AUDIO_DAC)
            .forEach { assertEquals(it.name, listOf(WiringPart.LOGIC_SWITCH), fuses(it)) }
        listOf(WiringPart.LEFT_MOTOR, WiringPart.RIGHT_MOTOR).forEach { assertEquals(it.name, listOf(WiringPart.MAIN_FUSE), fuses(it)) }
    }

    @Test
    fun everyUnitOnTheBoardPinsIsOnTheDiagram() {
        // Szenzorok, a 74HCT125 engedélyezése és a lap saját gombja: ezek a lábtáblázatban vannak, a rajzon nem külön elemek
        val onlyInPinTable = setOf(4, 21, 22, 16, 0, 36, 39, 14, 5, 15)
        val drawn = WiringPart.entries.flatMap { part ->
            Regex("""GPIO(\d+)""").findAll(part.details.joinToString()).map { it.groupValues[1].toInt() }
        }
        assertEquals(BOARD_PINS.map { it.gpio }.toSet() - onlyInPinTable, drawn.toSet())
    }

    @Test
    fun signalsReachEveryControlledUnit() {
        assertEquals(
            setOf(
                WiringPart.RECEIVER to WiringPart.CONTROLLER,
                WiringPart.CONTROLLER to WiringPart.AUDIO_DAC,
                WiringPart.AUDIO_DAC to WiringPart.AMPLIFIER,
                WiringPart.CONTROLLER to WiringPart.LEFT_ESC,
                WiringPart.CONTROLLER to WiringPart.RIGHT_ESC,
                WiringPart.CONTROLLER to WiringPart.TURRET_AND_GUN
            ),
            linked(LinkKind.SIGNAL)
        )
    }

    @Test
    fun everyConsumerIsWiredToTheCommonMinus() {
        // A biztosíték, a kapcsoló és a sönt a plusz ágban ül, a motor az ESC három fázisán
        val withoutMinus = setOf(
            WiringPart.LOGIC_SWITCH, WiringPart.MAIN_FUSE, WiringPart.AMPLIFIER_FUSE, WiringPart.TURRET_FUSE, WiringPart.MAIN_SWITCH,
            WiringPart.LEFT_SHUNT, WiringPart.RIGHT_SHUNT, WiringPart.LEFT_MOTOR, WiringPart.RIGHT_MOTOR, WiringPart.COMMON_MINUS
        )
        assertEquals((WiringPart.entries - withoutMinus).map { it to WiringPart.COMMON_MINUS }.toSet(), linked(LinkKind.MINUS))
        assertTrue(WiringPart.LINKS.filter { it.kind == LinkKind.MINUS }.none { it.isLive(WiringState.POWERED) })
    }

    @Test
    fun partsDoNotCoverEachOther() {
        val cells = WiringPart.entries.flatMap { part -> part.columns.map { part.row to it } }
        assertEquals(cells.size, cells.toSet().size)
    }
}
