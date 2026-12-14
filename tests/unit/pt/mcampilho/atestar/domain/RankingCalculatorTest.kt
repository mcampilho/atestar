package pt.mcampilho.atestar.domain

import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RankingCalculatorTest {
    private val now = LocalDateTime.of(2026, 12, 14, 12, 0)
    private val origin = Location(38.7000, -9.1000)

    private fun station(id: Int, brand: String, lat: Double, lon: Double = -9.1000) =
        Station(id, "S$id", brand, "Outro", "D", "M", "L", "A", "0000-000", lat, lon)

    private fun price(id: Int, milli: Int, fuel: FuelType = FuelType.GASOLINE_95, at: LocalDateTime = now) =
        FuelPrice(id, fuel, milli, at)

    @Test fun effectiveCostMatchesDocumentedExample() {
        // p=1.70, 10 km, 7 L/100 km, 40 L -> trip 1.4 L = 2.38 EUR, total 70.38, 1.7595 EUR/L
        val (eff, trip, total) = RankingCalculator.effectiveCost(1.70, 10.0, CarSettings(7.0, 40.0))
        assertEquals(2.38, trip, 1e-9)
        assertEquals(70.38, total, 1e-9)
        assertEquals(1.7595, eff, 1e-9)
    }

    @Test fun sortModesDiffer() {
        // near: 0 km, 1.700 (eff 1.700); mid: ~11 km, 1.600 (eff ~1.675); far: ~44 km, 1.500 (eff ~1.782)
        val snap = Snapshot(
            listOf(station(1, "A", 38.7000), station(2, "B", 38.8000), station(3, "C", 39.1000)),
            listOf(price(1, 1700), price(2, 1600), price(3, 1500)),
        )
        val base = RankingQuery(FuelType.GASOLINE_95, origin, SortMode.NEAREST, radiusKm = 60.0, now = now)
        assertEquals(listOf(1, 2, 3), RankingCalculator.rank(snap, base).map { it.station.id })
        assertEquals(listOf(3, 2, 1), RankingCalculator.rank(snap, base.copy(sort = SortMode.CHEAPEST)).map { it.station.id })
        // economical: the far station's round trip burns ~7.5 L, so it ends up the worst
        val eco = RankingCalculator.rank(snap, base.copy(sort = SortMode.ECONOMICAL)).map { it.station.id }
        assertEquals(listOf(2, 1, 3), eco)
    }

    @Test fun savingVsNearestIsPositiveForBetterStation() {
        val snap = Snapshot(
            listOf(station(1, "A", 38.7000), station(2, "B", 38.7500)),
            listOf(price(1, 1800), price(2, 1600)),
        )
        val r = RankingCalculator.rank(snap, RankingQuery(FuelType.GASOLINE_95, origin, SortMode.ECONOMICAL, now = now))
        assertEquals(2, r[0].station.id)
        assertTrue(r[0].savingVsNearest > 0)
        assertEquals(0.0, r.first { it.station.id == 1 }.savingVsNearest, 1e-9)
    }

    @Test fun filtersRadiusStaleBrandAndFuel() {
        val snap = Snapshot(
            listOf(station(1, "A", 38.7000), station(2, "B", 38.7100), station(3, "A", 40.0000), station(4, "A", 38.7200)),
            listOf(
                price(1, 1700),
                price(2, 1700, at = now.minusDays(8)),            // stale
                price(3, 1500),                                    // outside radius
                price(4, 1700, fuel = FuelType.DIESEL),            // other fuel
            ),
        )
        val q = RankingQuery(FuelType.GASOLINE_95, origin, SortMode.NEAREST, radiusKm = 25.0, now = now)
        assertEquals(listOf(1), RankingCalculator.rank(snap, q).map { it.station.id })
        assertEquals(emptyList(), RankingCalculator.rank(snap, q.copy(brands = setOf("b"))).map { it.station.id })
    }

    @Test fun brandDiscountIsApplied() {
        val snap = Snapshot(
            listOf(station(1, "Galp", 38.7000), station(2, "Repsol", 38.7000)),
            listOf(price(1, 1700), price(2, 1690)),
        )
        val q = RankingQuery(
            FuelType.GASOLINE_95, origin, SortMode.CHEAPEST, now = now,
            discountMilliByBrand = mapOf("GALP" to 120),
        )
        val r = RankingCalculator.rank(snap, q)
        assertEquals(1, r[0].station.id)
        assertEquals(1580, r[0].priceMilli)
    }
}

