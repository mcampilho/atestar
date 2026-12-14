package pt.mcampilho.atestar.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import pt.mcampilho.atestar.domain.FuelPrice
import pt.mcampilho.atestar.domain.FuelType
import pt.mcampilho.atestar.domain.Station
import java.time.LocalDateTime

@Entity(tableName = "station", indices = [Index("lat"), Index("lon")])
data class StationEntity(
    @PrimaryKey val id: Int,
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

@Entity(tableName = "price", primaryKeys = ["stationId", "fuelId"], indices = [Index("fuelId")])
data class PriceEntity(
    val stationId: Int,
    val fuelId: Int,
    val priceMilli: Int,
    /** ISO-8601 local date-time, e.g. 2026-12-08T10:25. */
    val updatedAt: String,
)

@Entity(tableName = "meta")
data class MetaEntity(@PrimaryKey val key: String, val value: String)

fun Station.toEntity() = StationEntity(id, name, brand, type, district, municipality, locality, address, postcode, lat, lon)
fun StationEntity.toDomain() = Station(id, name, brand, type, district, municipality, locality, address, postcode, lat, lon)
fun FuelPrice.toEntity() = PriceEntity(stationId, fuel.id, priceMilli, updatedAt.toString())

/** Returns null for rows of fuels or dates this app version does not know (forward compatibility). */
fun PriceEntity.toDomain(): FuelPrice? {
    val fuel = FuelType.fromId(fuelId) ?: return null
    val date = runCatching { LocalDateTime.parse(updatedAt) }.getOrNull() ?: return null
    return FuelPrice(stationId, fuel, priceMilli, date)
}

/** Opening hours etc. fetched on demand, stored as JSON with the time it was fetched (epoch millis). */
@Entity(tableName = "station_detail")
data class StationDetailEntity(
    @PrimaryKey val stationId: Int,
    val json: String,
    val fetchedAt: Long,
)
