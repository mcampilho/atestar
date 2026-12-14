package pt.mcampilho.atestar.domain

import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OpeningHoursTest {
    private fun detail(w: String?, s: String? = w, d: String? = w, h: String? = w) = StationDetail(w, s, d, h)
    private fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int = 0) = LocalDateTime.of(y, mo, d, h, mi)

    @Test fun parsesRealDgegFormats() {
        assertEquals(DayHours.Open24, OpeningHours.parse("Aberto 24 horas"))
        assertEquals(DayHours.Open24, OpeningHours.parse("00:00-00:00"))
        assertEquals(DayHours.Closed, OpeningHours.parse("Fechado"))
        assertEquals(DayHours.Unknown, OpeningHours.parse(""))
        assertEquals(DayHours.Unknown, OpeningHours.parse(null))
        assertEquals(DayHours.Unknown, OpeningHours.parse("Desconhecido"))
        assertEquals(DayHours.Ranges(listOf(420 until 1380)), OpeningHours.parse("07:00-23:00"))
        assertEquals(DayHours.Ranges(listOf(420 until 1440)), OpeningHours.parse("07:00-00:00"))
        assertEquals(DayHours.Ranges(listOf(360 until 1500)), OpeningHours.parse("06:00-01:00"))
        assertEquals(DayHours.Ranges(listOf(420 until 720, 840 until 1200)), OpeningHours.parse("07:00-12:00 / 14:00-20:00"))
    }

    @Test fun openNowSimpleRange() {
        val d = detail("07:00-23:00")
        assertEquals(true, OpeningHours.isOpen(d, at(2026, 12, 14, 12)))   // Monday
        assertEquals(false, OpeningHours.isOpen(d, at(2026, 12, 14, 23, 30)))
        assertEquals(false, OpeningHours.isOpen(d, at(2026, 12, 14, 6, 59)))
    }

    @Test fun overnightCarriesIntoNextDay() {
        val d = detail("06:00-01:00")
        assertEquals(true, OpeningHours.isOpen(d, at(2026, 12, 15, 0, 30)))
        assertEquals(false, OpeningHours.isOpen(d, at(2026, 12, 15, 1, 30)))
    }

    @Test fun usesSaturdaySundayAndHolidayColumns() {
        val d = StationDetail("07:00-22:00", "08:00-20:00", "Fechado", "09:00-13:00")
        assertEquals(true, OpeningHours.isOpen(d, at(2026, 12, 12, 19)))    // Saturday
        assertEquals(false, OpeningHours.isOpen(d, at(2026, 12, 13, 12)))   // Sunday
        assertEquals(false, OpeningHours.isOpen(d, at(2026, 12, 8, 15)))    // 8 Dec holiday (Tuesday)
        assertEquals(true, OpeningHours.isOpen(d, at(2026, 12, 8, 10)))
    }

    @Test fun unknownHoursGiveNull() = assertNull(OpeningHours.isOpen(detail(""), at(2026, 12, 14, 12)))

    @Test fun easterAndMovableHolidays() {
        assertEquals(LocalDate.of(2026, 4, 5), OpeningHours.easter(2026))
        assertEquals(LocalDate.of(2025, 4, 20), OpeningHours.easter(2025))
        val h = OpeningHours.holidays(2026)
        assertTrue(LocalDate.of(2026, 4, 3) in h)    // Good Friday
        assertTrue(LocalDate.of(2026, 6, 4) in h)    // Corpus Christi
        assertTrue(LocalDate.of(2026, 12, 25) in h)
        assertFalse(LocalDate.of(2026, 12, 24) in h)
        assertEquals(13, h.size)
    }
}
