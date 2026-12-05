package fyi.slot.konkr

import org.junit.Assert.assertEquals
import org.junit.Test

class ExternalLaunchTest {
    @Test fun threeDsCodeIsTheProductCode() {
        val header = ByteArray(ExternalLaunch.HEADER_BYTES)
        "NCSD".toByteArray().copyInto(header, 0x100)
        "CTR-P-ECLA".toByteArray().copyInto(header, 0x1150)
        assertEquals("ECLA", ExternalLaunch.gameCode(Systems.N3DS, header))
        assertEquals("", ExternalLaunch.gameCode(Systems.N3DS, header.copyOf(0x110)))
    }
}
