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

    /** Last known fix immediately when available, otherwise one fresh fix (8 s timeout). */
    suspend fun current(): Location? {
        if (!hasPermission()) return null
        return try {
            lastKnown() ?: withTimeoutOrNull(8_000) { fresh() }
        } catch (_: SecurityException) {
            null
        }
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
        return suspendCancellableCoroutine { cont ->
            val signal = CancellationSignal()
            cont.invokeOnCancellation { signal.cancel() }
            LocationManagerCompat.getCurrentLocation(manager, provider, signal, ContextCompat.getMainExecutor(context)) {
                cont.resume(it?.let { l -> Location(l.latitude, l.longitude) })
            }
        }
    }
}
