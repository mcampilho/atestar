package pt.mcampilho.atestar.domain

import java.time.Duration
import java.time.LocalDateTime
import java.util.Locale

enum class AgeUnit { MINUTES, HOURS, DAYS }

data class Age(val unit: AgeUnit, val value: Long)

/** Pure text helpers (no Android), so they can be unit tested. */
object Format {
    /** 1639 -> "1,639" (pt/es) or "1.639" (en). */
    fun priceText(milli: Int, locale: Locale): String = String.format(locale, "%.3f", milli / 1000.0)

    fun moneyText(eur: Double, locale: Locale): String = String.format(locale, "%.2f", eur)

    /** Under 10 km one decimal, otherwise whole kilometres. */
    fun distanceText(km: Double, locale: Locale): String =
        if (km < 10) String.format(locale, "%.1f", km) else String.format(locale, "%.0f", km)

    fun ageOf(updatedAt: LocalDateTime, now: LocalDateTime): Age {
        val d = Duration.between(updatedAt, now).coerceAtLeast(Duration.ZERO)
        return when {
            d.toHours() < 1 -> Age(AgeUnit.MINUTES, d.toMinutes())
            d.toDays() < 1 -> Age(AgeUnit.HOURS, d.toHours())
            else -> Age(AgeUnit.DAYS, d.toDays())
        }
    }
}
