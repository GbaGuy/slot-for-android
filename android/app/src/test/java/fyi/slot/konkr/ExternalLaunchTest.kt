package fyi.slot.konkr

import org.junit.Assert.assertEquals
import org.junit.Test

class ExternalLaunchTest {
    @Test fun threeDsCodeIsTheTitleId() {
        val header = ByteArray(ExternalLaunch.HEADER_BYTES)
        "NCSD".toByteArray().copyInto(header, 0x100)
        byteArrayOf(0x00, 0xC5.toByte(), 0x11, 0, 0, 0, 0x04, 0).copyInto(header, 0x108)
        assertEquals("000400000011C500", ExternalLaunch.gameCode(Systems.N3DS, header))
        assertEquals("", ExternalLaunch.gameCode(Systems.N3DS, header.copyOf(0x10F)))
    }
}
