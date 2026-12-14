package pt.mcampilho.atestar.data.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import pt.mcampilho.atestar.domain.Location
import kotlin.coroutines.resume

/** Foreground-only location using the platform LocationManager (no Google Play Services). */
class LocationProvider(private val context: Context) {
    private val manager get() = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    fun hasPermission(): Boolean =
        listOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION).any {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }

    /**
     * Last known fix immediately when available, otherwise one fresh fix (8 s timeout).
     * With [forceFresh] (the user asked "centre on me") a new fix is requested first (10 s timeout) and the
     * last known one is only the fallback, because it can be hours old or from another place.
     */
    suspend fun current(forceFresh: Boolean = false): Location? {
        if (!hasPermission()) return null
        return try {
            if (forceFresh) freshPreferGps() ?: lastKnown()
            else lastKnown() ?: withTimeoutOrNull(8_000) { fresh() }
        } catch (_: SecurityException) {
            null
        }
    }

    private fun hasFine() = ContextCompat.checkSelfPermission(
        context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** GPS first (accurate, needs the precise permission), then the network provider, which can be as coarse as a city centre. */
    private suspend fun freshPreferGps(): Location? {
        val order = buildList {
            if (hasFine()) add(LocationManager.GPS_PROVIDER to 12_000L)
            add(LocationManager.NETWORK_PROVIDER to 5_000L)
        }
        for ((provider, timeout) in order) {
            if (!manager.isProviderEnabled(provider)) continue
            withTimeoutOrNull(timeout) { fresh(provider) }?.let { return it }
        }
        return null
    }

    @Suppress("MissingPermission")
    private fun lastKnown(): Location? =
        manager.getProviders(true)
            .mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
            ?.let { Location(it.latitude, it.longitude) }

    @Suppress("MissingPermission")
    private suspend fun fresh(): Location? {
        val provider = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
            .firstOrNull { manager.isProviderEnabled(it) } ?: return null
        return fresh(provider)
    }

    @Suppress("MissingPermission")
    private suspend fun fresh(provider: String): Location? {
        return suspendCancellableCoroutine { cont ->
            val signal = CancellationSignal()
            cont.invokeOnCancellation { signal.cancel() }
            LocationManagerCompat.getCurrentLocation(manager, provider, signal, ContextCompat.getMainExecutor(context)) {
                cont.resume(it?.let { l -> Location(l.latitude, l.longitude) })
            }
        }
    }
}
