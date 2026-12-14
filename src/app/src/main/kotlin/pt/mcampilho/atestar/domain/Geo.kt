package pt.mcampilho.atestar.domain

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

object Geo {
    private const val EARTH_RADIUS_KM = 6371.0088

    /** Great-circle distance in km. */
    fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return 2 * EARTH_RADIUS_KM * asin(sqrt(a))
    }

    fun distanceKm(a: Location, station: Station): Double =
        haversineKm(a.lat, a.lon, station.lat, station.lon)

    /** Rough bounding box of Portugal incl. Madeira and the Azores; filters bad coordinates. */
    fun isInPortugal(lat: Double, lon: Double): Boolean =
        lat in 32.3..42.3 && lon in -31.5..-6.0
}
