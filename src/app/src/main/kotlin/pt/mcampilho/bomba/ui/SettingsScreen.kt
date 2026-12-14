package pt.mcampilho.bomba.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import pt.mcampilho.bomba.R
import pt.mcampilho.bomba.data.prefs.parsePositiveDecimal
import java.util.Locale

@Composable
fun SettingsScreen(state: UiState, vm: MainViewModel, modifier: Modifier = Modifier) {
    val s = state.settings
    var showPlace by remember { mutableStateOf(false) }
    var showDiscount by remember { mutableStateOf(false) }
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.settings_car), style = MaterialTheme.typography.titleMedium)
        NumberField(stringResource(R.string.settings_consumption), s.consumptionLPer100Km) { v ->
            vm.update { it.copy(consumptionLPer100Km = v) }
        }
        NumberField(stringResource(R.string.settings_fill_litres), s.fillLitres) { v ->
            vm.update { it.copy(fillLitres = v) }
        }
        NumberField(stringResource(R.string.settings_stale_days), s.maxAgeDays.toDouble()) { v ->
            vm.update { it.copy(maxAgeDays = v.toInt().coerceAtLeast(1)) }
        }

        Text(stringResource(R.string.settings_discounts), style = MaterialTheme.typography.titleMedium)
        s.discountMilliByBrand.toSortedMap().forEach { (brand, milli) ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    stringResource(R.string.settings_discount_item, brand, String.format(Locale.getDefault(), "%.1f", milli / 10.0)),
                    Modifier.padding(top = 12.dp),
                )
                TextButton(onClick = { vm.update { it.copy(discountMilliByBrand = it.discountMilliByBrand - brand) } }) {
                    Text(stringResource(R.string.action_clear))
                }
            }
        }
        TextButton(onClick = { showDiscount = true }, enabled = state.brands.isNotEmpty()) {
            Text(stringResource(R.string.settings_add_discount))
        }

        Text(stringResource(R.string.settings_place), style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(s.manualPlace ?: stringResource(R.string.settings_place_gps), Modifier.padding(top = 12.dp))
            TextButton(onClick = { showPlace = true }, enabled = state.municipalities.isNotEmpty()) {
                Text(stringResource(R.string.location_choose_place))
            }
        }

        Text(stringResource(R.string.settings_about), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.settings_about_dgeg), style = MaterialTheme.typography.bodySmall)
    }

    if (showPlace) {
        PlaceDialog(state.municipalities, onDismiss = { showPlace = false },
            onPick = { place -> vm.update { it.copy(manualPlace = place) }; showPlace = false },
            onUseGps = if (s.manualPlace != null) ({ vm.update { it.copy(manualPlace = null) }; showPlace = false }) else null)
    }
    if (showDiscount) {
        var brand by remember { mutableStateOf<String?>(null) }
        var cents by remember { mutableStateOf("") }
        val centsValue = parsePositiveDecimal(cents)
        AlertDialog(
            onDismissRequest = { showDiscount = false },
            confirmButton = {
                TextButton(enabled = brand != null && centsValue != null, onClick = {
                    val b = brand!!.uppercase()
                    val milli = (centsValue!! * 10).toInt()
                    vm.update { it.copy(discountMilliByBrand = it.discountMilliByBrand + (b to milli)) }
                    showDiscount = false
                }) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = { TextButton(onClick = { showDiscount = false }) { Text(stringResource(R.string.action_cancel)) } },
            title = { Text(stringResource(R.string.settings_add_discount)) },
            text = {
                Column {
                    OutlinedTextField(
                        value = cents, onValueChange = { cents = it }, singleLine = true,
                        label = { Text(stringResource(R.string.settings_discount_cents)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                    Column(Modifier.padding(top = 8.dp).verticalScroll(rememberScrollState()).weight(1f, fill = false)) {
                        state.brands.forEach { b ->
                            Text(
                                b,
                                Modifier.fillMaxWidth().clickable { brand = b }.padding(vertical = 10.dp),
                                color = if (b == brand) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                fontWeight = if (b == brand) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                }
            },
        )
    }
}

@Composable
private fun NumberField(label: String, value: Double, onValid: (Double) -> Unit) {
    var text by remember(value) { mutableStateOf(trimNumber(value)) }
    OutlinedTextField(
        value = text,
        onValueChange = { t -> text = t; parsePositiveDecimal(t)?.let(onValid) },
        label = { Text(label) },
        singleLine = true,
        isError = parsePositiveDecimal(text) == null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth(),
    )
}

private fun trimNumber(v: Double): String =
    if (v == v.toLong().toDouble()) v.toLong().toString() else v.toString()

