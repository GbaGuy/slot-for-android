package fyi.slot.konkr

import org.junit.Assert.assertEquals
import org.junit.Test

class ExternalBoxArtTest {
    @Test fun namesTryTheFileThenWithoutRevisionThenTitleAndRegion() {
        assertEquals(listOf(
            "Pokemon Alpha Sapphire (USA) (En,Ja,Fr,De,Es,It,Ko) (Rev 2)",
            "Pokemon Alpha Sapphire (USA) (En,Ja,Fr,De,Es,It,Ko)",
            "Pokemon Alpha Sapphire (USA)"),
            ExternalBoxArt.names("Pokemon Alpha Sapphire (USA) (En,Ja,Fr,De,Es,It,Ko) (Rev 2).3ds"))
        assertEquals(listOf("Mario _ Luigi (USA)"), ExternalBoxArt.names("Mario & Luigi (USA).nds"))
    }
}
