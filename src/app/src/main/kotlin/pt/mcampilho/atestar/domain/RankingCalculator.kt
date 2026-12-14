package pt.mcampilho.atestar.domain

import java.time.Duration
import java.time.LocalDateTime

enum class SortMode { NEAREST, CHEAPEST, ECONOMICAL }

/** User's car and fill-up settings used by the "most economical" ranking. */
data class CarSettings(
    val consumptionLPer100Km: Double = 6.5,
    val fillLitres: Double = 40.0,
)

data class RankingQuery(
    val fuel: FuelType,
    val origin: Location,
    val sort: SortMode,
    val car: CarSettings = CarSettings(),
    val radiusKm: Double = 25.0,
    val brands: Set<String> = emptySet(),
    /** Discount per litre by brand (upper-case), in thousandths of EUR. */
    val discountMilliByBrand: Map<String, Int> = emptyMap(),
    val maxAgeDays: Long = 7,
    val now: LocalDateTime = LocalDateTime.now(),
)

data class RankedStation(
    val station: Station,
    val priceMilli: Int,
    val updatedAt: LocalDateTime,
    val distanceKm: Double,
    val roadKm: Double,
    /** EUR actually paid per litre put in the car, including the fuel burnt on the round trip. */
    val effectivePerLitre: Double,
    val tripCost: Double,
    val totalCost: Double,
    /** Saving vs the nearest station for one fill-up (EUR); 0 for the nearest itself. */
    val savingVsNearest: Double = 0.0,
)

object RankingCalculator {
    /** Road distance is estimated as straight line times this factor. */
    const val DETOUR_FACTOR = 1.3

    fun effectiveCost(priceEur: Double, roadKm: Double, car: CarSettings): Triple<Double, Double, Double> {
        val tripLitres = 2 * roadKm * car.consumptionLPer100Km / 100.0
        val tripCost = tripLitres * priceEur
        val total = car.fillLitres * priceEur + tripCost
        return Triple(total / car.fillLitres, tripCost, total)
    }

    fun rank(snapshot: Snapshot, q: RankingQuery): List<RankedStation> {
        val stations = snapshot.stations.associateBy { it.id }
        val brandsUpper = q.brands.map { it.uppercase() }.toSet()
        val maxAge = Duration.ofDays(q.maxAgeDays)

        val candidates = snapshot.prices.asSequence()
            .filter { it.fuel == q.fuel && it.priceMilli > 0 }
            .filter { Duration.between(it.updatedAt, q.now) <= maxAge }
            .mapNotNull { price ->
                val st = stations[price.stationId] ?: return@mapNotNull null
                if (brandsUpper.isNotEmpty() && st.brand.uppercase() !in brandsUpper) return@mapNotNull null
                val dist = Geo.distanceKm(q.origin, st)
                if (dist > q.radiusKm) return@mapNotNull null
                val discount = q.discountMilliByBrand[st.brand.uppercase()] ?: 0
                val priceEur = (price.priceMilli - discount).coerceAtLeast(1) / 1000.0
                val road = dist * DETOUR_FACTOR
                val (eff, trip, total) = effectiveCost(priceEur, road, q.car)
                RankedStation(st, price.priceMilli - discount, price.updatedAt, dist, road, eff, trip, total)
            }
            .toList()

        val nearest = candidates.minByOrNull { it.distanceKm }
        val withSaving = candidates.map {
            if (nearest == null) it
            else it.copy(savingVsNearest = (nearest.effectivePerLitre - it.effectivePerLitre) * q.car.fillLitres)
        }
        return when (q.sort) {
            SortMode.NEAREST -> withSaving.sortedBy { it.distanceKm }
            SortMode.CHEAPEST -> withSaving.sortedWith(compareBy({ it.priceMilli }, { it.distanceKm }))
            SortMode.ECONOMICAL -> withSaving.sortedWith(compareBy({ it.effectivePerLitre }, { it.distanceKm }))
        }
    }
}
