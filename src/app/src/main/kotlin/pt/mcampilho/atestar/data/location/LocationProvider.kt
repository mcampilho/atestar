package pt.mcampilho.atestar.data.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import pt.mcampilho.atestar.domain.Location
import kotlin.coroutines.resume

/** A position together with how reliable it is. */
data class Fix(val location: Location, val accuracyM: Float, val provider: String) {
    /** Good enough to say "this is where the user is" (Wi-Fi/GPS), not just a city-level guess. */
    val isPrecise: Boolean get() = accuracyM <= PRECISE_LIMIT_M

    companion object {
        const val PRECISE_LIMIT_M = 1_500f
    }
}

/** Foreground-only location using the platform LocationManager (no Google Play Services). */
class LocationProvider(private val context: Context) {
    private val manager get() = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    fun hasPermission(): Boolean =
        listOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION).any {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }

    private fun hasFine() = ContextCompat.checkSelfPermission(
        context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** Last known position immediately when available (it may be old or coarse), otherwise one fresh fix (8 s). */
    suspend fun current(): Location? {
        if (!hasPermission()) return null
        return try {
            lastKnown() ?: withTimeoutOrNull(8_000) { fresh(firstEnabled()) }?.let { Location(it.latitude, it.longitude) }
        } catch (_: SecurityException) {
            null
        }
    }

    /**
     * A new position for "centre on me": GPS and the network provider are asked at the same time, so the answer
     * comes as soon as the network (Wi-Fi/cell) gives a precise one, even indoors where GPS has no fix. If neither
     * is precise the most accurate one is returned and the caller decides what to tell the user. A stored last
     * known position is only used when it is very recent, because an old one can be from another place.
     */
    suspend fun locateNow(): Fix? {
        if (!hasPermission()) return null
        return try {
            coroutineScope {
                val gps = if (hasFine() && enabled(LocationManager.GPS_PROVIDER))
                    async { withTimeoutOrNull(GPS_WAIT_MS) { fresh(LocationManager.GPS_PROVIDER) } } else null
                val net = if (enabled(LocationManager.NETWORK_PROVIDER))
                    async { withTimeoutOrNull(NETWORK_WAIT_MS) { fresh(LocationManager.NETWORK_PROVIDER) } } else null

                val n = net?.await()?.toFix()
                if (n != null && n.isPrecise) {
                    gps?.cancel()
                    return@coroutineScope n
                }
                val g = gps?.await()?.toFix()
                listOfNotNull(g, n).minByOrNull { it.accuracyM } ?: recentLastKnown()
            }
        } catch (_: SecurityException) {
            null
        }
    }

    private fun enabled(provider: String) = runCatching { manager.isProviderEnabled(provider) }.getOrDefault(false)

    private fun firstEnabled(): String =
        listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER).firstOrNull { enabled(it) }
            ?: LocationManager.NETWORK_PROVIDER

    /** A GPS reading without an accuracy value (e.g. a simulated one) counts as precise; other providers without one do not. */
    private fun android.location.Location.toFix(): Fix {
        val p = provider ?: ""
        val accuracyM = when {
            hasAccuracy() -> accuracy
            p == LocationManager.GPS_PROVIDER -> 10f
            else -> Float.MAX_VALUE
        }
        return Fix(Location(latitude, longitude), accuracyM, p)
    }

    @Suppress("MissingPermission")
    private fun lastKnown(): Location? =
        manager.getProviders(true)
            .mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
            ?.let { Location(it.latitude, it.longitude) }

    @Suppress("MissingPermission")
    private fun recentLastKnown(): Fix? =
        listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
            .filter { System.currentTimeMillis() - it.time <= RECENT_MS }
            .map { it.toFix() }
            .minByOrNull { it.accuracyM }

    @Suppress("MissingPermission")
    private suspend fun fresh(provider: String): android.location.Location? =
        suspendCancellableCoroutine { cont ->
            val signal = CancellationSignal()
            cont.invokeOnCancellation { signal.cancel() }
            LocationManagerCompat.getCurrentLocation(manager, provider, signal, ContextCompat.getMainExecutor(context)) {
                cont.resume(it)
            }
        }

    private companion object {
        const val GPS_WAIT_MS = 15_000L
        const val NETWORK_WAIT_MS = 8_000L
        const val RECENT_MS = 2 * 60_000L
    }
}
