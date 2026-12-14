package pt.mcampilho.atestar.domain

import kotlinx.serialization.Serializable
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.MonthDay

/** Extra data fetched per station (DGEG `GetDadosPosto`): opening hours as DGEG writes them, services, payments. */
@Serializable
data class StationDetail(
    val weekdays: String? = null,
    val saturday: String? = null,
    val sunday: String? = null,
    val holidays: String? = null,
    val services: List<String> = emptyList(),
    val payments: List<String> = emptyList(),
)

enum class DayKind { WEEKDAY, SATURDAY, SUNDAY, HOLIDAY }

/** Parsed hours of one day type. Ranges are in minutes from midnight; end <= start means it crosses midnight. */
sealed interface DayHours {
    data object Open24 : DayHours
    data object Closed : DayHours
    data object Unknown : DayHours
    data class Ranges(val ranges: List<IntRange>) : DayHours
}

object OpeningHours {
    private val rangeRegex = Regex("""(\d{1,2}):(\d{2})\s*-\s*(\d{1,2}):(\d{2})""")

    /** Understands "07:00-23:00", several ranges, "Aberto 24 horas", "00:00-00:00", "Fechado"; else Unknown. */
    fun parse(text: String?): DayHours {
        val t = text?.trim().orEmpty()
        if (t.isEmpty()) return DayHours.Unknown
        if (t.contains("24", ignoreCase = true) && t.contains("hora", ignoreCase = true)) return DayHours.Open24
        if (t.equals("Fechado", ignoreCase = true)) return DayHours.Closed
        val ranges = rangeRegex.findAll(t).mapNotNull { m ->
            val (h1, m1, h2, m2) = m.destructured
            val start = h1.toInt() * 60 + m1.toInt()
            val end = h2.toInt() * 60 + m2.toInt()
            if (h1.toInt() > 24 || h2.toInt() > 24 || m1.toInt() > 59 || m2.toInt() > 59) null else start to end
        }.toList()
        if (ranges.isEmpty()) return DayHours.Unknown
        if (ranges.any { it.first == it.second }) return DayHours.Open24      // 00:00-00:00
        return DayHours.Ranges(ranges.map { it.first until (if (it.second <= it.first) it.second + 1440 else it.second) })
    }

    fun dayKind(date: LocalDate): DayKind = when {
        isHoliday(date) -> DayKind.HOLIDAY
        date.dayOfWeek == DayOfWeek.SATURDAY -> DayKind.SATURDAY
        date.dayOfWeek == DayOfWeek.SUNDAY -> DayKind.SUNDAY
        else -> DayKind.WEEKDAY
    }

    fun hoursFor(detail: StationDetail, kind: DayKind): DayHours = parse(
        when (kind) {
            DayKind.WEEKDAY -> detail.weekdays
            DayKind.SATURDAY -> detail.saturday
            DayKind.SUNDAY -> detail.sunday
            DayKind.HOLIDAY -> detail.holidays
        },
    )

    /** true/false when known, null when the hours of today are unknown. */
    fun isOpen(detail: StationDetail, now: LocalDateTime): Boolean? {
        val today = hoursFor(detail, dayKind(now.toLocalDate()))
        val minute = now.hour * 60 + now.minute
        val yesterday = hoursFor(detail, dayKind(now.toLocalDate().minusDays(1)))
        // A range of yesterday that ran past midnight can still be open now.
        val carryOver = (yesterday as? DayHours.Ranges)?.ranges?.any { it.last >= 1440 && minute <= it.last - 1440 } == true
        return when (today) {
            DayHours.Open24 -> true
            DayHours.Unknown -> if (carryOver) true else null
            DayHours.Closed -> carryOver
            is DayHours.Ranges -> carryOver || today.ranges.any { minute in it }
        }
    }

    // --- Portuguese national holidays ---------------------------------------------------------

    fun isHoliday(date: LocalDate): Boolean = date in holidays(date.year)

    fun holidays(year: Int): Set<LocalDate> {
        val easter = easter(year)
        val fixed = listOf(
            MonthDay.of(1, 1), MonthDay.of(4, 25), MonthDay.of(5, 1), MonthDay.of(6, 10), MonthDay.of(8, 15),
            MonthDay.of(10, 5), MonthDay.of(11, 1), MonthDay.of(12, 1), MonthDay.of(12, 8), MonthDay.of(12, 25),
        ).map { it.atYear(year) }
        return (fixed + listOf(easter.minusDays(2), easter, easter.plusDays(60))).toSet()   // Good Friday, Easter, Corpus Christi
    }

    /** Gregorian Easter Sunday (Meeus/Jones/Butcher). */
    fun easter(year: Int): LocalDate {
        val a = year % 19
        val b = year / 100
        val c = year % 100
        val d = b / 4
        val e = b % 4
        val f = (b + 8) / 25
        val g = (b - f + 1) / 3
        val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4
        val k = c % 4
        val l = (32 + 2 * e + 2 * i - h - k) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val month = (h + l - 7 * m + 114) / 31
        val day = (h + l - 7 * m + 114) % 31 + 1
        return LocalDate.of(year, month, day)
    }
}
