package hu.maus145.dashboard.protocol

/**
 * Toleráns ASCII telemetria-parser a következő sorformátumhoz:
 * T:1500,1502,1000,2000;M:1500,1500;V:12.4;VMIN:11.8;S:2;B:3;FS:0
 *
 * Hibás, zajos vagy csonka sor esetén kivétel nélkül null-t ad vissza (R07).
 */
object TelemetryParser {

    private fun String?.toReading(): Float? = this?.trim()?.toFloatOrNull()?.takeIf { it.isFinite() }

    fun parseLine(rawLine: String): TelemetrySnapshot? {
        val line = rawLine.trim()
        if (line.isEmpty()) return null

        val fields = mutableMapOf<String, String>()
        for (segment in line.split(';')) {
            val idx = segment.indexOf(':')
            if (idx <= 0 || idx >= segment.lastIndex) continue
            val key = segment.substring(0, idx).trim().uppercase()
            val value = segment.substring(idx + 1).trim()
            fields[key] = value
        }

        val tParts = fields["T"]?.split(',') ?: return null
        val mParts = fields["M"]?.split(',') ?: return null
        if (tParts.size != 4 || mParts.size != 2) return null

        val ch1 = tParts[0].trim().toIntOrNull() ?: return null
        val ch2 = tParts[1].trim().toIntOrNull() ?: return null
        val ch3 = tParts[2].trim().toIntOrNull() ?: return null
        val ch4 = tParts[3].trim().toIntOrNull() ?: return null
        val d6 = mParts[0].trim().toIntOrNull() ?: return null
        val d7 = mParts[1].trim().toIntOrNull() ?: return null

        val vbat = fields["V"]?.replace(',', '.')?.toFloatOrNull() ?: return null
        val vmin = fields["VMIN"]?.replace(',', '.')?.toFloatOrNull() ?: return null
        val slew = fields["S"]?.toIntOrNull() ?: return null
        val bPos = fields["B"]?.toIntOrNull() ?: return null
        val fsCount = fields["FS"]?.toIntOrNull() ?: return null

        if (!vbat.isFinite() || !vmin.isFinite()) return null

        val vcc = fields["VCC"]?.replace(',', '.')?.toFloatOrNull()?.takeIf { it.isFinite() } ?: 5.0f
        val mcuTemp = fields["TMP"]?.toIntOrNull() ?: 31
        val rxHz = fields["HZ"]?.toIntOrNull() ?: 50

        val estopActive = when (fields["E"]) {
            "1" -> true
            "0" -> false
            else -> null
        }

        val amps = fields["I"]?.split(',')

        return TelemetrySnapshot(
            ch1Us = ch1,
            ch2Us = ch2,
            ch3Us = ch3,
            ch4Us = ch4,
            d6Us = d6,
            d7Us = d7,
            vbatVolts = vbat,
            vminVolts = vmin,
            slewRatePct = slew,
            benediniPos = bPos,
            failSafeCount = fsCount,
            vccVolts = vcc,
            mcuTempC = mcuTemp,
            rxHz = rxHz,
            estopActive = estopActive,
            stopReason = fields["F"]?.toIntOrNull()?.let { code -> StopReason.entries.find { it.code == code } },
            leftAmps = amps?.getOrNull(0).toReading(),
            rightAmps = amps?.getOrNull(1).toReading(),
            driveTempC = fields["MT"].toReading()
        )
    }
}
