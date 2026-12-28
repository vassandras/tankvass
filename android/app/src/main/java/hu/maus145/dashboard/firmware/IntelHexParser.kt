package hu.maus145.dashboard.firmware

data class FlashPage(
    val wordAddress: Int,
    val data: ByteArray
)

/**
 * Szabványos Intel HEX (.hex) dekódoló ATmega328P (128 B page) flash programozáshoz.
 */
object IntelHexParser {
    const val ATMEGA328P_PAGE_SIZE: Int = 128

    fun parseToPages(hexContent: String, pageSize: Int = ATMEGA328P_PAGE_SIZE): Result<List<FlashPage>> = runCatching {
        val memory = sortedMapOf<Int, Byte>()
        var upperBaseAddress = 0
        var sawEof = false

        for ((lineNo, raw) in hexContent.lineSequence().withIndex()) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            require(line.startsWith(":")) { "Érvénytelen Intel HEX sor (${lineNo + 1}): hiányzó ':'" }
            require(line.length >= 11 && line.length % 2 == 1) { "Hibás sorhossz (${lineNo + 1})" }

            val byteCount = line.substring(1, 3).toInt(16)
            val address = line.substring(3, 7).toInt(16)
            val recordType = line.substring(7, 9).toInt(16)
            val expectedLen = 11 + byteCount * 2
            require(line.length == expectedLen) { "Bájthossz-eltérés a(z) ${lineNo + 1}. sorban" }

            var sum = byteCount + (address shr 8) + (address and 0xFF) + recordType
            val payload = ByteArray(byteCount)
            for (i in 0 until byteCount) {
                val b = line.substring(9 + i * 2, 11 + i * 2).toInt(16)
                payload[i] = b.toByte()
                sum += b
            }
            val checksum = line.substring(9 + byteCount * 2, expectedLen).toInt(16)
            require(((sum + checksum) and 0xFF) == 0) { "Checksum hiba a(z) ${lineNo + 1}. sorban" }

            when (recordType) {
                0x00 -> {
                    val base = upperBaseAddress + address
                    for (i in payload.indices) {
                        memory[base + i] = payload[i]
                    }
                }
                0x01 -> {
                    sawEof = true
                    break
                }
                0x02 -> {
                    require(byteCount == 2) { "Hibás 02 rekord (${lineNo + 1})" }
                    upperBaseAddress = (((payload[0].toInt() and 0xFF) shl 8) or (payload[1].toInt() and 0xFF)) shl 4
                }
                0x04 -> {
                    require(byteCount == 2) { "Hibás 04 rekord (${lineNo + 1})" }
                    upperBaseAddress = (((payload[0].toInt() and 0xFF) shl 8) or (payload[1].toInt() and 0xFF)) shl 16
                }
            }
        }

        require(sawEof) { "Hiányzó Intel HEX EOF (:00000001FF) rekord" }
        require(memory.isNotEmpty()) { "Üres Intel HEX tartalom" }

        val maxAddr = memory.lastKey()
        val pages = mutableListOf<FlashPage>()
        var pageStart = 0
        while (pageStart <= maxAddr) {
            var hasData = false
            val buf = ByteArray(pageSize) { 0xFF.toByte() }
            for (offset in 0 until pageSize) {
                val b = memory[pageStart + offset]
                if (b != null) {
                    buf[offset] = b
                    hasData = true
                }
            }
            if (hasData) {
                pages.add(FlashPage(wordAddress = pageStart / 2, data = buf))
            }
            pageStart += pageSize
        }
        pages
    }
}
