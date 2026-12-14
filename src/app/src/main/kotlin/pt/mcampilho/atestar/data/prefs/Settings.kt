package pt.mcampilho.atestar.data.prefs

import pt.mcampilho.atestar.domain.CarSettings
import pt.mcampilho.atestar.domain.FuelType
import pt.mcampilho.atestar.domain.SortMode

data class Settings(
    val fuel: FuelType = FuelType.GASOLINE_95,
    val sort: SortMode = SortMode.ECONOMICAL,
    val radiusKm: Int = 25,
    val brands: Set<String> = emptySet(),
    val consumptionLPer100Km: Double = 6.5,
    val fillLitres: Double = 40.0,
    val maxAgeDays: Int = 7,
    /** Discount per litre by brand (upper-case), thousandths of EUR. */
    val discountMilliByBrand: Map<String, Int> = emptyMap(),
    /** When set, the origin is the centre of this municipality instead of the GPS fix. */
    val manualPlace: String? = null,
) {
    val car get() = CarSettings(consumptionLPer100Km, fillLitres)
}

/** Discounts are stored as a string set of "BRAND=milli" entries. */
object DiscountCodec {
    fun encode(map: Map<String, Int>): Set<String> = map.map { (k, v) -> "$k=$v" }.toSet()

    fun decode(entries: Set<String>): Map<String, Int> =
        entries.mapNotNull { e ->
            val i = e.lastIndexOf('=')
            if (i <= 0) return@mapNotNull null
            val milli = e.substring(i + 1).toIntOrNull() ?: return@mapNotNull null
            e.substring(0, i) to milli
        }.toMap()
}

/** Parses a user-typed decimal accepting both "6,5" and "6.5"; null if invalid or not positive. */
fun parsePositiveDecimal(text: String): Double? =
    text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 && it.isFinite() }
