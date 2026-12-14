package pt.mcampilho.atestar.data.prefs

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SettingsTest {
    @Test fun discountCodecRoundTrips() {
        val map = mapOf("GALP" to 120, "PINGO DOCE" to 60, "A=B" to 10)
        assertEquals(map, DiscountCodec.decode(DiscountCodec.encode(map)))
    }

    @Test fun discountCodecIgnoresGarbage() {
        assertEquals(mapOf("GALP" to 5), DiscountCodec.decode(setOf("GALP=5", "bad", "X=abc", "=3")))
    }

    @Test fun decimalParsingAcceptsCommaAndDot() {
        assertEquals(6.5, parsePositiveDecimal("6,5"))
        assertEquals(40.0, parsePositiveDecimal(" 40 "))
        assertNull(parsePositiveDecimal("0"))
        assertNull(parsePositiveDecimal("-3"))
        assertNull(parsePositiveDecimal("abc"))
        assertNull(parsePositiveDecimal(""))
    }
}
