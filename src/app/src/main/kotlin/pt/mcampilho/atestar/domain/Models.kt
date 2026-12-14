package pt.mcampilho.atestar.domain

import java.time.LocalDateTime

/** Road fuels offered by the app. [id] is the DGEG `idsTiposComb` value. */
enum class FuelType(val id: Int, val unit: PriceUnit = PriceUnit.PER_LITRE) {
    GASOLINE_95(3201),
    GASOLINE_95_SPECIAL(3205),
    GASOLINE_98(3400),
    GASOLINE_98_SPECIAL(3405),
    DIESEL(2101),
    DIESEL_SPECIAL(2105),
    LPG(1120),
    CNG_KG(1143, PriceUnit.PER_KG),
    LNG_KG(1142, PriceUnit.PER_KG);

    companion object {
        fun fromId(id: Int): FuelType? = entries.firstOrNull { it.id == id }
    }
}

enum class PriceUnit { PER_LITRE, PER_KG }

data class Station(
    val id: Int,
    val name: String,
    val brand: String,
    val type: String,
    val district: String,
    val municipality: String,
    val locality: String,
    val address: String,
    val postcode: String,
    val lat: Double,
    val lon: Double,
)

/** Price in thousandths of EUR (1,639 EUR -> 1639) to avoid floating point errors. */
data class FuelPrice(
    val stationId: Int,
    val fuel: FuelType,
    val priceMilli: Int,
    val updatedAt: LocalDateTime,
)

data class Snapshot(val stations: List<Station>, val prices: List<FuelPrice>)

data class Location(val lat: Double, val lon: Double)
