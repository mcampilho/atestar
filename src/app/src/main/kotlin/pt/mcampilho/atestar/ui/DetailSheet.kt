package pt.mcampilho.atestar.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import pt.mcampilho.atestar.R
import pt.mcampilho.atestar.domain.AgeUnit
import pt.mcampilho.atestar.domain.DayHours
import pt.mcampilho.atestar.domain.Format
import pt.mcampilho.atestar.domain.OpeningHours
import java.util.Locale

@Composable
private fun hoursText(raw: String?): String = when (val h = OpeningHours.parse(raw)) {
    DayHours.Open24 -> stringResource(R.string.hours_24h)
    DayHours.Closed -> stringResource(R.string.hours_closed)
    DayHours.Unknown -> stringResource(R.string.hours_unknown_short)
    is DayHours.Ranges -> h.ranges.joinToString(", ") { r ->
        val end = (r.last + 1) % 1440
        String.format(Locale.ROOT, "%02d:%02d–%02d:%02d", r.first / 60, r.first % 60, end / 60, end % 60)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailSheet(ui: DetailUi, state: UiState, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val st = ui.station
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(st.name, style = MaterialTheme.typography.titleLarge)
            Text("${st.brand} · ${st.type}", style = MaterialTheme.typography.bodyMedium)
            Text("${st.address}, ${st.postcode} ${st.locality}", style = MaterialTheme.typography.bodyMedium)

            val d = ui.detail
            val open = d?.let { OpeningHours.isOpen(it, state.now) }
            Text(
                when {
                    ui.loading -> stringResource(R.string.detail_loading)
                    d == null -> stringResource(R.string.detail_unavailable)
                    open == true -> stringResource(R.string.open_now)
                    open == false -> stringResource(R.string.closed_now)
                    else -> stringResource(R.string.hours_unknown)
                },
                style = MaterialTheme.typography.titleMedium,
                color = if (open == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 8.dp),
            )

            Section(stringResource(R.string.detail_prices))
            ui.prices.forEach { p ->
                val age = Format.ageOf(p.updatedAt, state.now)
                val ageText = when (age.unit) {
                    AgeUnit.MINUTES -> stringResource(R.string.age_minutes, age.value.toInt())
                    AgeUnit.HOURS -> stringResource(R.string.age_hours, age.value.toInt())
                    AgeUnit.DAYS -> stringResource(R.string.age_days, age.value.toInt())
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${stringResource(p.fuel.labelRes())} · $ageText")
                    Text(Format.priceText(p.priceMilli, locale), fontWeight = FontWeight.Bold)
                }
            }

            if (d != null) {
                Section(stringResource(R.string.hours_title))
                HoursRow(stringResource(R.string.hours_weekdays), hoursText(d.weekdays))
                HoursRow(stringResource(R.string.hours_saturday), hoursText(d.saturday))
                HoursRow(stringResource(R.string.hours_sunday), hoursText(d.sunday))
                HoursRow(stringResource(R.string.hours_holidays), hoursText(d.holidays))
                if (d.services.isNotEmpty()) {
                    Section(stringResource(R.string.detail_services))
                    Text(d.services.joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
                }
                if (d.payments.isNotEmpty()) {
                    Section(stringResource(R.string.detail_payments))
                    Text(d.payments.joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                TextButton(onClick = { openNavigation(context, st) }) { Text(stringResource(R.string.action_navigate)) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
            }
        }
    }
}

@Composable
private fun Section(title: String) =
    Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 10.dp))

@Composable
private fun HoursRow(label: String, value: String) =
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label)
        Text(value)
    }
