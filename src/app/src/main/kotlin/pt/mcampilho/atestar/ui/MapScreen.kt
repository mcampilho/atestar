package pt.mcampilho.atestar.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.launch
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
import androidx.compose.ui.platform.LocalResources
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

/** The usual "my location" symbol: a small filled circle inside a ring, with four ticks (like a sun). */
@Composable
private fun MyLocationIcon(color: Color) {
    Canvas(Modifier.size(24.dp)) {
        val c = center
        val unit = size.minDimension / 24f
        val stroke = 2f * unit
        drawCircle(color, radius = 3.5f * unit, center = c)
        drawCircle(color, radius = 7f * unit, center = c, style = Stroke(width = stroke))
        for ((dx, dy) in listOf(0f to -1f, 1f to 0f, 0f to 1f, -1f to 0f)) {
            drawLine(
                color, Offset(c.x + dx * 9.5f * unit, c.y + dy * 9.5f * unit),
                Offset(c.x + dx * 12f * unit, c.y + dy * 12f * unit), strokeWidth = stroke, cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
fun MapScreen(state: UiState, vm: MainViewModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val resources = LocalResources.current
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

    fun centreOn(lat: Double, lon: Double, zoom: Double = 12.0) {
        map.controller.setZoom(zoom)
        map.controller.setCenter(GeoPoint(lat, lon))
    }
    LaunchedEffect(state.origin) {
        val o = state.origin
        if (!centered && o != null) { centreOn(o.lat, o.lon); centered = true }
    }

    // "Centre on me": asks for a fresh fix (the stored one can be old), and for the permission if missing.
    val scope = rememberCoroutineScope()
    var locating by remember { mutableStateOf(false) }
    fun locateAndCentre() {
        if (locating) return
        locating = true
        scope.launch {
            val fix = vm.locateMe()
            locating = false
            when {
                fix == null -> Toast.makeText(context, R.string.map_location_unavailable, Toast.LENGTH_LONG).show()
                fix.isPrecise -> centreOn(fix.location.lat, fix.location.lon, zoom = 14.0)
                // Only a city-level guess (e.g. no GPS indoors): do not move the map to a wrong place.
                else -> Toast.makeText(
                    context, resources.getString(R.string.map_location_coarse, String.format(locale, "%.0f", fix.accuracyM / 1000f)),
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (vm.hasLocationPermission()) locateAndCentre()
        else Toast.makeText(context, R.string.map_location_unavailable, Toast.LENGTH_LONG).show()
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
        }

        val recentreLabel = stringResource(R.string.map_recenter)
        Surface(
            onClick = {
                if (vm.hasLocationPermission()) locateAndCentre()
                else permission.launch(arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 3.dp,
            shadowElevation = 4.dp,
            modifier = Modifier.align(Alignment.TopEnd).padding(top = 64.dp, end = 8.dp).size(48.dp)
                .semantics { contentDescription = recentreLabel },
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (locating) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                else MyLocationIcon(MaterialTheme.colorScheme.primary)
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


