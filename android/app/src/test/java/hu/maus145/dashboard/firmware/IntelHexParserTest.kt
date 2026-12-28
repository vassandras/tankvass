package hu.maus145.dashboard.firmware

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IntelHexParserTest {

    @Test
    fun parseToPages_decodesValidHexInto128BytePage() {
        val hex = """
            :040000000C94340028
            :00000001FF
        """.trimIndent()

        val result = IntelHexParser.parseToPages(hex)
        assertTrue(result.isSuccess)
        val pages = result.getOrThrow()
        assertEquals(1, pages.size)
        assertEquals(0, pages[0].wordAddress)
        assertEquals(128, pages[0].data.size)
        assertEquals(0x0C, pages[0].data[0].toInt() and 0xFF)
        assertEquals(0x94, pages[0].data[1].toInt() and 0xFF)
        assertEquals(0x34, pages[0].data[2].toInt() and 0xFF)
        assertEquals(0x00, pages[0].data[3].toInt() and 0xFF)
        assertEquals(0xFF, pages[0].data[4].toInt() and 0xFF)
    }

    @Test
    fun parseToPages_rejectsBadChecksumAndMissingEof() {
        val badChecksum = ":040000000C943400FF\n:00000001FF"
        assertTrue(IntelHexParser.parseToPages(badChecksum).isFailure)

        val missingEof = ":040000000C9434000C"
        assertTrue(IntelHexParser.parseToPages(missingEof).isFailure)
    }
}
