package hu.maus145.dashboard.domain

import hu.maus145.dashboard.protocol.StopReason
import hu.maus145.dashboard.protocol.TelemetrySnapshot
import java.util.Locale
import kotlin.math.abs

/** A bekötés egy eleme a rajzon: rács-sor, első és utolsó oszlop (0–3). A 0–1. oszlop a logika, a 2–3. a hajtás. */
enum class WiringPart(
    val label: String,
    val row: Int,
    val columns: IntRange,
    val details: List<Pair<String, String>>
) {
    BATTERY(
        "3S LiPo akku", 0, 0..3,
        listOf(
            "Csatlakozó" to "XT90, mindkét ág innen indul",
            "Mérés" to "GPIO32, 47 kΩ + 10 kΩ osztón, a logikai kapcsoló után",
            "Riasztás" to "10,5 V / 9,5 V"
        )
    ),
    LOGIC_SWITCH(
        "5 A biztosíték, kapcsoló", 1, 0..1,
        listOf(
            "Vezeték" to "20 AWG, forrasztott",
            "Védelem" to "5 A",
            "Hol ágazik le" to "az XT90 tank felőli oldalán, a hajtás főkapcsolója előtt"
        )
    ),
    MAIN_FUSE(
        "Fő biztosíték, 40 A", 1, 2..3,
        listOf(
            "Típus" to "MIDI 40 A, nagyobb nem tehető be",
            "Vezeték" to "10 AWG, saruval",
            "Hely" to "legfeljebb 15 cm-re az akkutól"
        )
    ),
    AMPLIFIER_FUSE(
        "2 A biztosíték", 2, 0..0,
        listOf("Mit véd" to "a hang végfokot és a vezetékét", "Védelem" to "2 A", "Vezeték" to "20 AWG, forrasztott")
    ),
    AMPLIFIER(
        "Hang végfok", 3, 0..0,
        listOf("Vezeték" to "20 AWG, forrasztott", "Hangjel" to "a PCM5102 DAC analóg kimenetéről")
    ),
    CONVERTER(
        "5 V-os átalakító", 2, 1..1,
        listOf(
            "Típus" to "XL4015, 5,1 V-ra állítva az ESP32 rákötése előtt",
            "Bemenet" to "Schottky-dióda és 4700 µF a feszültségesés ellen; figyelj a polaritásra",
            "Vezeték" to "20 AWG, forrasztott"
        )
    ),
    MAIN_SWITCH(
        "Főkapcsoló, 100 A", 2, 2..3,
        listOf(
            "Mit kapcsol" to "csak a hajtást, a vezérlő tovább fut",
            "Hely" to "kívülről elérhető",
            "Mérés" to "a bal INA226 (0x40) feszültsége"
        )
    ),
    RECEIVER(
        "Futaba R617FS", 3, 1..1,
        listOf(
            "Jel" to "CH1–CH4: GPIO34, GPIO35, GPIO33, GPIO27, BSS138 szintillesztőn át",
            "Táp" to "5,1 V az átalakítóról; a gyári leírás 4,8 V-os vagy 6,0 V-os tápot ad meg",
            "Fontos" to "a jelek feszültsége nincs kimérve"
        )
    ),
    CONTROLLER(
        "ESP32 vezérlő", 4, 1..1,
        listOf("Táp" to "5,1 V az átalakítóról", "ESC-jelek" to "74HCT125, 330 Ω a jelszálban", "Futaba-jelek" to "BSS138 szintillesztő")
    ),
    AUDIO_DAC(
        "PCM5102 DAC", 4, 0..0,
        listOf(
            "Jel" to "BCK GPIO18, LRCK GPIO19, DIN GPIO17",
            "SCK-láb" to "a mínuszra kötve, mert az ESP32 nem ad külön órajelet",
            "Táp" to "3,3 V az ESP32 lapról; javaslat, a megvett modul leírásával egyeztesd",
            "Fontos" to "a firmware még nem ad ki hangot"
        )
    ),
    LEFT_SHUNT(
        "Bal árammérő", 3, 2..2,
        listOf("Típus" to "100 A / 75 mV sönt + INA226 (0x40)", "Vezeték" to "12 AWG", "Riasztás" to "30 A")
    ),
    RIGHT_SHUNT(
        "Jobb árammérő", 3, 3..3,
        listOf("Típus" to "100 A / 75 mV sönt + INA226 (0x41)", "Vezeték" to "12 AWG", "Riasztás" to "30 A")
    ),
    LEFT_ESC("Bal ESC", 4, 2..2, escDetails(gpio = 25)),
    RIGHT_ESC("Jobb ESC", 4, 3..3, escDetails(gpio = 26)),
    TURRET_FUSE(
        "10 A biztosíték", 5, 1..1,
        listOf(
            "Mit véd" to "a torony és a löveg ágát, a főkapcsoló után",
            "Védelem" to "legfeljebb 10 A, a végleges érték a motorok mérése után"
        )
    ),
    TURRET_AND_GUN(
        "Torony és löveg", 5, 0..0,
        listOf(
            "Jel" to "GPIO23 torony, GPIO13 löveg, 74HCT125-ön át",
            "Fontos" to "a motorok kiméréséig ne kösd be"
        )
    ),
    LEFT_MOTOR("Bal motor", 5, 2..2, listOf("Típus" to "Hurricane XL 7T", "Bekötés" to "3 fázis, meglévő dugó")),
    RIGHT_MOTOR("Jobb motor", 5, 3..3, listOf("Típus" to "Hurricane XL 7T", "Bekötés" to "3 fázis, meglévő dugó")),
    COMMON_MINUS(
        "Közös mínuszpont", 6, 0..3,
        listOf("Szabály" to "minden mínusz ide fut, kapcsoló és biztosíték nélkül")
    );

    companion object {
        /** Itt van, mert fájlszintű értékként az elemek elkészülte előtt jönne létre. */
        val LINKS = listOf(
            WiringLink(BATTERY, LOGIC_SWITCH),
            WiringLink(BATTERY, MAIN_FUSE),
            WiringLink(LOGIC_SWITCH, AMPLIFIER_FUSE),
            WiringLink(AMPLIFIER_FUSE, AMPLIFIER),
            WiringLink(LOGIC_SWITCH, CONVERTER),
            WiringLink(CONVERTER, RECEIVER),
            WiringLink(CONVERTER, CONTROLLER),
            WiringLink(CONTROLLER, AUDIO_DAC),
            WiringLink(MAIN_FUSE, MAIN_SWITCH),
            WiringLink(MAIN_SWITCH, LEFT_SHUNT),
            WiringLink(MAIN_SWITCH, RIGHT_SHUNT),
            WiringLink(MAIN_SWITCH, TURRET_FUSE),
            WiringLink(TURRET_FUSE, TURRET_AND_GUN),
            WiringLink(LEFT_SHUNT, LEFT_ESC),
            WiringLink(RIGHT_SHUNT, RIGHT_ESC),
            WiringLink(LEFT_ESC, LEFT_MOTOR, LinkKind.MOTOR_PHASE),
            WiringLink(RIGHT_ESC, RIGHT_MOTOR, LinkKind.MOTOR_PHASE),
            WiringLink(RECEIVER, CONTROLLER, LinkKind.SIGNAL),
            WiringLink(CONTROLLER, AUDIO_DAC, LinkKind.SIGNAL),
            WiringLink(AUDIO_DAC, AMPLIFIER, LinkKind.SIGNAL),
            WiringLink(CONTROLLER, LEFT_ESC, LinkKind.SIGNAL),
            WiringLink(CONTROLLER, RIGHT_ESC, LinkKind.SIGNAL),
            WiringLink(CONTROLLER, TURRET_AND_GUN, LinkKind.SIGNAL)
        ) + listOf(BATTERY, CONVERTER, AMPLIFIER, RECEIVER, CONTROLLER, AUDIO_DAC, LEFT_ESC, RIGHT_ESC, TURRET_AND_GUN)
            .map { WiringLink(it, COMMON_MINUS, LinkKind.MINUS) }
    }
}

enum class LinkKind { POWER, SIGNAL, MINUS, MOTOR_PHASE }

data class WiringLink(val from: WiringPart, val to: WiringPart, val kind: LinkKind = LinkKind.POWER) {
    /** Csak a táp lehet élő: a motorfázist, a jelet és a mínuszt semmi nem méri. */
    fun isLive(source: WiringState) = kind == LinkKind.POWER && source == WiringState.POWERED
}

private fun escDetails(gpio: Int) = listOf(
    "Típus" to "meglévő Modelcraft, EC3 csatlakozó",
    "Jel" to "GPIO$gpio, 74HCT125-ön át; jel és mínusz",
    "Fontos" to "a jelkábel piros szála kihúzva és szigetelve",
    "Beállítás" to "az ESC-kártyán LiPo 11,1 V"
)

/** Az ESP32 egy lába. A [firmwareName] a `config.h` neve; `null`, ha a tervben szerepel, de a firmware még nem használja. */
data class BoardPin(val gpio: Int, val use: String, val firmwareName: String?)

val BOARD_PINS = listOf(
    BoardPin(34, "Futaba CH1, gáz", "RC[0]"),
    BoardPin(35, "Futaba CH2, kormány", "RC[1]"),
    BoardPin(33, "Futaba CH3, leállító", "RC[2]"),
    BoardPin(27, "Futaba CH4", "RC[3]"),
    BoardPin(25, "Bal ESC", "ESC_LEFT"),
    BoardPin(26, "Jobb ESC", "ESC_RIGHT"),
    BoardPin(23, "Torony", "TURRET"),
    BoardPin(13, "Löveg-orsó", "SPINDLE"),
    BoardPin(4, "74HCT125 engedélyezés (OE), 10 kΩ felhúzás 3,3 V-ra", "OUTPUT_DISABLE"),
    BoardPin(21, "I²C SDA: árammérők", "I2C_SDA"),
    BoardPin(22, "I²C SCL: árammérők", "I2C_SCL"),
    BoardPin(16, "DS18B20 hőmérők, 4,7 kΩ felhúzás 3,3 V-ra", "TEMPERATURE"),
    BoardPin(32, "Akku feszültsége, 47 kΩ + 10 kΩ osztó, 100 nF", "BATTERY"),
    BoardPin(0, "Párosítás törlése, a lap BOOT gombja", "PAIRING_BUTTON"),
    BoardPin(36, "Bal motor Hall-jele", null),
    BoardPin(39, "Jobb motor Hall-jele", null),
    BoardPin(14, "Löveg felső végállása", null),
    BoardPin(5, "Löveg alsó végállása", null),
    BoardPin(15, "Torony nullpont", null),
    BoardPin(18, "PCM5102 BCK", null),
    BoardPin(19, "PCM5102 LRCK", null),
    BoardPin(17, "PCM5102 DIN", null)
)

enum class WiringState(val label: String) {
    POWERED("áram alatt"),
    OFF("nincs áram"),
    ALARM("riasztás"),

    /** Nem méri szenzor, vagy a szenzor nem él. Soha nem mutatható működőnek. */
    NO_DATA("nincs adat")
}

data class WiringStatus(val state: WiringState, val reading: String? = null)

private val NO_DATA = WiringStatus(WiringState.NO_DATA)
/** A firmware `MAX_AMPS_PER_SIDE` határa. */
const val MAX_AMPS_PER_SIDE = 30f

/** @param telemetry `null`, ha nincs élő kapcsolat a vezérlővel */
fun wiringStatus(part: WiringPart, telemetry: TelemetrySnapshot?, batteryVolts: Float, batteryAlarm: VminAlarmLevel): WiringStatus {
    if (telemetry == null) return NO_DATA
    return when (part) {
        WiringPart.BATTERY -> when {
            batteryVolts <= 0f || batteryAlarm == VminAlarmLevel.NO_DATA -> NO_DATA
            batteryAlarm == VminAlarmLevel.OK -> WiringStatus(WiringState.POWERED, hungarian("%.1f V", batteryVolts))
            else -> WiringStatus(WiringState.ALARM, hungarian("%.1f V", batteryVolts))
        }
        WiringPart.CONTROLLER -> WiringStatus(WiringState.POWERED, "él")
        WiringPart.MAIN_SWITCH -> driveStatus(telemetry, "be")
        WiringPart.LEFT_SHUNT -> shuntStatus(telemetry, telemetry.leftAmps)
        WiringPart.RIGHT_SHUNT -> shuntStatus(telemetry, telemetry.rightAmps)
        WiringPart.LEFT_ESC -> escStatus(telemetry, telemetry.d6Us)
        WiringPart.RIGHT_ESC -> escStatus(telemetry, telemetry.d7Us)
        WiringPart.LOGIC_SWITCH, WiringPart.MAIN_FUSE, WiringPart.AMPLIFIER_FUSE, WiringPart.AMPLIFIER, WiringPart.CONVERTER,
        WiringPart.RECEIVER, WiringPart.AUDIO_DAC, WiringPart.TURRET_FUSE, WiringPart.TURRET_AND_GUN,
        WiringPart.LEFT_MOTOR, WiringPart.RIGHT_MOTOR, WiringPart.COMMON_MINUS -> NO_DATA
    }
}

private fun driveStatus(telemetry: TelemetrySnapshot, poweredReading: String): WiringStatus = when (telemetry.driveOn) {
    true -> WiringStatus(WiringState.POWERED, poweredReading)
    false -> WiringStatus(WiringState.OFF)
    null -> NO_DATA
}

private fun shuntStatus(telemetry: TelemetrySnapshot, amps: Float?): WiringStatus = when {
    amps == null -> NO_DATA
    abs(amps) > MAX_AMPS_PER_SIDE -> WiringStatus(WiringState.ALARM, hungarian("%.1f A", amps))
    else -> driveStatus(telemetry, hungarian("%.1f A", amps))
}

private fun escStatus(telemetry: TelemetrySnapshot, pulseUs: Int): WiringStatus =
    if (telemetry.stopReason == StopReason.OVERHEAT) WiringStatus(WiringState.ALARM, "túl meleg")
    else driveStatus(telemetry, "$pulseUs µs")

private fun hungarian(format: String, value: Float) = String.format(Locale.forLanguageTag("hu-HU"), format, value)

/** Az első bekapcsolás egy lépése. [isMeasured]: az app méri, a többit a felhasználó pipálja. */
enum class PowerUpStep(val id: String, val text: String, val isMeasured: Boolean = false) {
    ESC_CARD("esc_card_3s", "Mindkét ESC-n LiPo 11,1 V van beállítva a kártyával."),
    CONVERTER("converter_5v1", "Az átalakító kimenete multiméterrel 5,1 V."),
    RED_WIRES("esc_red_wires", "Az ESC-jelkábelek piros szála kihúzva és szigetelve."),
    CAPACITORS("esc_capacitors", "Az ESC-k kondenzátorai épek, nem púposak."),
    FUSE("fuse_40a", "A 40 A-es biztosíték a helyén van."),
    RAISED("tracks_raised", "A lánctalpak fel vannak emelve."),
    LOGIC_ON("logic_on", "Logikai kapcsoló be, a kapcsolat él.", isMeasured = true),
    NEUTRAL("neutral_1500", "Mindkét ESC-jel semleges, 1500 µs.", isMeasured = true),
    DRIVE_ON("drive_on", "Hajtás főkapcsoló be.", isMeasured = true)
}

/** A mért lépések állása; `null`, ha nincs adat. */
fun measuredStep(step: PowerUpStep, telemetry: TelemetrySnapshot?): Boolean? = when (step) {
    PowerUpStep.LOGIC_ON -> telemetry != null
    PowerUpStep.NEUTRAL -> telemetry?.let { it.d6Us == 1500 && it.d7Us == 1500 }
    PowerUpStep.DRIVE_ON -> telemetry?.driveOn
    else -> null
}
