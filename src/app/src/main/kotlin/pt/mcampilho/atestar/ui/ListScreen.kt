package pt.mcampilho.atestar.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import pt.mcampilho.atestar.R
import pt.mcampilho.atestar.data.repo.RefreshState
import pt.mcampilho.atestar.domain.AgeUnit
import pt.mcampilho.atestar.domain.Format
import pt.mcampilho.atestar.domain.FuelType
import pt.mcampilho.atestar.domain.RankedStation
import pt.mcampilho.atestar.domain.SortMode
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

private val RADII = listOf(5, 10, 25, 50, 100)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListScreen(state: UiState, vm: MainViewModel, modifier: Modifier = Modifier) {
    val locale = LocalConfiguration.current.locales[0]
    val s = state.settings
    var showBrands by remember { mutableStateOf(false) }
    var showRadius by remember { mutableStateOf(false) }
    var showPlace by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        vm.refreshLocation()
    }

    LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp)) {
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(FuelType.entries) { f ->
                    FilterChip(selected = f == s.fuel, onClick = { vm.update { it.copy(fuel = f) } },
                        label = { Text(stringResource(f.labelRes())) })
                }
            }
        }
        item {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SortMode.entries.forEachIndexed { i, mode ->
                    SegmentedButton(
                        selected = mode == s.sort,
                        onClick = { vm.update { it.copy(sort = mode) } },
                        shape = SegmentedButtonDefaults.itemShape(i, SortMode.entries.size),
                    ) { Text(stringResource(mode.labelRes()), maxLines = 1) }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(onClick = { showRadius = true }, label = { Text(stringResource(R.string.radius_chip, s.radiusKm)) })
                AssistChip(onClick = { showBrands = true }, label = {
                    Text(if (s.brands.isEmpty()) stringResource(R.string.brands_all) else stringResource(R.string.brands_n, s.brands.size))
                })
            }
        }
        item { StatusLine(state, vm, locale) }

        if (state.origin == null) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.location_needed_title), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.location_needed_body))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = {
                                permission.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION))
                            }) { Text(stringResource(R.string.location_allow)) }
                            TextButton(onClick = { showPlace = true }) { Text(stringResource(R.string.location_choose_place)) }
                        }
                    }
                }
            }
        } else {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (s.manualPlace != null) stringResource(R.string.near_place, s.manualPlace) else stringResource(R.string.near_you),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    TextButton(onClick = { showPlace = true }) { Text(stringResource(R.string.location_choose_place)) }
                }
            }
            if (!state.hasData) {
                if (state.refresh != RefreshState.Refreshing) item { Text(stringResource(R.string.empty_no_data)) }
            } else if (state.items.isEmpty()) {
                item { Text(stringResource(R.string.empty_no_results, s.radiusKm)) }
            }
            items(state.items, key = { it.station.id }) { item -> StationCard(item, state, locale) { vm.openDetail(item.station.id) } }
        }
    }

    if (showRadius) {
        AlertDialog(
            onDismissRequest = { showRadius = false },
            confirmButton = { TextButton(onClick = { showRadius = false }) { Text(stringResource(R.string.action_ok)) } },
            title = { Text(stringResource(R.string.radius_title)) },
            text = {
                Column {
                    RADII.forEach { r ->
                        TextButton(onClick = { vm.update { it.copy(radiusKm = r) }; showRadius = false }) {
                            Text(stringResource(R.string.radius_chip, r),
                                fontWeight = if (r == s.radiusKm) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                }
            },
        )
    }
    if (showBrands) {
        var chosen by remember { mutableStateOf(s.brands) }
        AlertDialog(
            onDismissRequest = { showBrands = false },
            confirmButton = {
                TextButton(onClick = { vm.update { it.copy(brands = chosen) }; showBrands = false }) {
                    Text(stringResource(R.string.action_ok))
                }
            },
            dismissButton = { TextButton(onClick = { chosen = emptySet() }) { Text(stringResource(R.string.action_clear)) } },
            title = { Text(stringResource(R.string.brands_title)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    state.brands.forEach { b ->
                        Row(Modifier.fillMaxWidth().clickable {
                            chosen = if (b in chosen) chosen - b else chosen + b
                        }, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Checkbox(checked = b in chosen, onCheckedChange = null)
                            Text(b, Modifier.padding(top = 12.dp))
                        }
                    }
                }
            },
        )
    }
    if (showPlace) {
        PlaceDialog(state.municipalities, onDismiss = { showPlace = false }, onPick = { place ->
            vm.update { it.copy(manualPlace = place) }
            showPlace = false
        }, onUseGps = if (s.manualPlace != null) ({
            vm.update { it.copy(manualPlace = null) }; showPlace = false
        }) else null)
    }
}

@Composable
fun PlaceDialog(municipalities: List<String>, onDismiss: () -> Unit, onPick: (String) -> Unit, onUseGps: (() -> Unit)?) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
        dismissButton = onUseGps?.let { { TextButton(onClick = it) { Text(stringResource(R.string.settings_place_gps)) } } },
        title = { Text(stringResource(R.string.place_title)) },
        text = {
            LazyColumn {
                items(municipalities) { m ->
                    Text(m, Modifier.fillMaxWidth().clickable { onPick(m) }.padding(vertical = 12.dp))
                }
            }
        },
    )
}

@Composable
private fun StatusLine(state: UiState, vm: MainViewModel, locale: Locale) {
    val fmt = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).withLocale(locale)
    val text = when (val r = state.refresh) {
        RefreshState.Refreshing -> stringResource(R.string.status_updating)
        is RefreshState.Failed -> stringResource(R.string.status_failed, r.message)
        RefreshState.Idle -> {
            val data = state.dataDate?.format(fmt)
            val checked = state.lastRefreshMillis?.let {
                LocalDateTime.ofInstant(Instant.ofEpochMilli(it), ZoneId.systemDefault()).format(fmt)
            }
            if (data != null && checked != null) stringResource(R.string.status_line, data, checked) else ""
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
        TextButton(onClick = vm::refreshNow, enabled = state.refresh != RefreshState.Refreshing) {
            Text(stringResource(R.string.action_refresh))
        }
    }
}

@Composable
fun StationCard(item: RankedStation, state: UiState, locale: Locale, onClick: () -> Unit) {
    val s = state.settings
    val age = Format.ageOf(item.updatedAt, state.now)
    val ageText = when (age.unit) {
        AgeUnit.MINUTES -> stringResource(R.string.age_minutes, age.value.toInt())
        AgeUnit.HOURS -> stringResource(R.string.age_hours, age.value.toInt())
        AgeUnit.DAYS -> stringResource(R.string.age_days, age.value.toInt())
    }
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text(item.station.name, style = MaterialTheme.typography.titleMedium, maxLines = 2)
                Text("${item.station.brand} · ${item.station.locality}", style = MaterialTheme.typography.bodyMedium)
                Text(
                    "${stringResource(R.string.card_distance, Format.distanceText(item.distanceKm, locale))} · $ageText",
                    style = MaterialTheme.typography.bodySmall,
                )
                if (s.sort == SortMode.ECONOMICAL) {
                    Text(
                        stringResource(
                            R.string.card_eco_line, Format.distanceText(s.fillLitres, locale),
                            Format.moneyText(item.totalCost, locale), Format.moneyText(item.tripCost, locale),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (item.savingVsNearest >= 0.01) {
                        Text(stringResource(R.string.card_saving, Format.moneyText(item.savingVsNearest, locale)),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            Column {
                Text(Format.priceText(item.priceMilli, locale), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.card_per_litre), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}


