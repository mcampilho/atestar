package pt.mcampilho.atestar.domain

import java.time.LocalDateTime
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

class FormatTest {
    private val pt = Locale.forLanguageTag("pt-PT")
    private val en = Locale.ENGLISH
    private val now = LocalDateTime.of(2026, 12, 14, 12, 0)

    @Test fun priceTextUsesLocaleSeparator() {
        assertEquals("1,639", Format.priceText(1639, pt))
        assertEquals("1.639", Format.priceText(1639, en))
        assertEquals("2,100", Format.priceText(2100, pt))
    }

    @Test fun distanceAndMoney() {
        assertEquals("0,8", Format.distanceText(0.84, pt))
        assertEquals("12", Format.distanceText(11.6, pt))
        assertEquals("52.10", Format.moneyText(52.1, en))
    }

    @Test fun ageBuckets() {
        assertEquals(Age(AgeUnit.MINUTES, 5), Format.ageOf(now.minusMinutes(5), now))
        assertEquals(Age(AgeUnit.HOURS, 3), Format.ageOf(now.minusHours(3).minusMinutes(10), now))
        assertEquals(Age(AgeUnit.DAYS, 6), Format.ageOf(now.minusDays(6), now))
        assertEquals(Age(AgeUnit.MINUTES, 0), Format.ageOf(now.plusMinutes(5), now))  // clock skew
    }
}
