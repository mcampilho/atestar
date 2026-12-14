package pt.mcampilho.atestar.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import pt.mcampilho.atestar.R
import pt.mcampilho.atestar.domain.Format
import pt.mcampilho.atestar.domain.FuelType
import pt.mcampilho.atestar.domain.Station
import java.io.File
import java.util.Locale

fun openNavigation(context: Context, station: Station) {
    val uri = Uri.parse("geo:${station.lat},${station.lon}?q=${station.lat},${station.lon}(${Uri.encode(station.name)})")
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, R.string.detail_no_app, Toast.LENGTH_SHORT).show()
    }
}

@Composable
fun MapScreen(state: UiState, vm: MainViewModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val density = context.resources.displayMetrics.density
    val overlay = remember { PriceOverlay(density) }
    var selected by remember { mutableStateOf<Int?>(null) }
    var centered by remember { mutableStateOf(false) }

    val map = remember {
        // Tiles are cached under the app's own cache dir (no storage permission needed).
        Configuration.getInstance().apply {
            userAgentValue = "Atestar-Android/0.1 (${context.packageName})"
            osmdroidBasePath = File(context.cacheDir, "osmdroid")
            osmdroidTileCache = File(osmdroidBasePath, "tiles")
        }
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            minZoomLevel = 5.0
            controller.setZoom(6.5)
            controller.setCenter(GeoPoint(39.6, -8.0))
            overlays.add(overlay)
        }
    }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> map.onResume()
                Lifecycle.Event.ON_PAUSE -> map.onPause()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); map.onDetach() }
    }

    fun recentre() {
        state.origin?.let {
            map.controller.setZoom(12.0)
            map.controller.setCenter(GeoPoint(it.lat, it.lon))
        }
    }
    LaunchedEffect(state.origin) {
        if (!centered && state.origin != null) { recentre(); centered = true }
    }

    val min = state.items.minOfOrNull { it.priceMilli } ?: 0
    val max = state.items.maxOfOrNull { it.priceMilli } ?: 0
    val pins = state.items.map {
        Pin(it.station.id, it.station.lat, it.station.lon, Format.priceText(it.priceMilli, locale),
            PinColors.colorFor(it.priceMilli, min, max), it.priceMilli)
    }
    val originPoint = state.origin?.let { GeoPoint(it.lat, it.lon) }

    Box(modifier.fillMaxSize()) {
        AndroidView(
            factory = { map },
            modifier = Modifier.fillMaxSize(),
            // Reads the current values so this block re-runs (and the map redraws) whenever they change.
            update = {
                overlay.pins = pins
                overlay.selectedId = selected
                overlay.origin = originPoint
                overlay.onTap = { id -> selected = id }
                it.invalidate()
            },
        )

        Column(Modifier.align(Alignment.TopStart).padding(8.dp)) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(FuelType.entries) { f ->
                    FilterChip(
                        selected = f == state.settings.fuel,
                        onClick = { vm.update { it.copy(fuel = f) } },
                        label = { Text(stringResource(f.labelRes())) },
                        colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                        ),
                    )
                }
            }
            if (state.origin != null) {
                Surface(shape = MaterialTheme.shapes.medium, tonalElevation = 2.dp, modifier = Modifier.padding(top = 4.dp)) {
                    TextButton(onClick = ::recentre) { Text(stringResource(R.string.map_recenter)) }
                }
            }
        }

        val sel = state.items.firstOrNull { it.station.id == selected }
        Column(Modifier.align(Alignment.BottomCenter).padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (sel != null) {
                StationCard(sel, state, locale) { vm.openDetail(sel.station.id) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(shape = MaterialTheme.shapes.medium, tonalElevation = 2.dp) {
                        TextButton(onClick = { vm.openDetail(sel.station.id) }) { Text(stringResource(R.string.action_details)) }
                    }
                    Surface(shape = MaterialTheme.shapes.medium, tonalElevation = 2.dp) {
                        TextButton(onClick = { openNavigation(context, sel.station) }) { Text(stringResource(R.string.action_navigate)) }
                    }
                }
            }
            Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f), shape = MaterialTheme.shapes.extraSmall) {
                Text(stringResource(R.string.osm_attribution), Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}


