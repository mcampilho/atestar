package pt.mcampilho.atestar.data.remote

import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PriceParserTest {
    @Test fun parsesCommaPrice() = assertEquals(2137, PriceParser.parsePriceMilli("2,137 €"))
    @Test fun parsesPerLitreSuffix() = assertEquals(1799, PriceParser.parsePriceMilli("1,799 €/litro"))
    @Test fun parsesDotPrice() = assertEquals(1639, PriceParser.parsePriceMilli("1.639"))
    @Test fun rejectsEmptyAndZero() {
        assertNull(PriceParser.parsePriceMilli(null))
        assertNull(PriceParser.parsePriceMilli(""))
        assertNull(PriceParser.parsePriceMilli("0,000 €"))
        assertNull(PriceParser.parsePriceMilli("n/d"))
    }
    @Test fun parsesDate() =
        assertEquals(LocalDateTime.of(2026, 12, 8, 10, 25), PriceParser.parseDate("2026-12-08 10:25"))
    @Test fun badDateIsNull() {
        assertNull(PriceParser.parseDate("08/12/2026"))
        assertNull(PriceParser.parseDate(null))
    }
}
