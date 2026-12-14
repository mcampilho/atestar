package pt.mcampilho.atestar.data.prefs

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import pt.mcampilho.atestar.domain.FuelType
import pt.mcampilho.atestar.domain.SortMode

/** User settings kept on the device (SharedPreferences), exposed as a StateFlow. */
class SettingsStore(private val prefs: SharedPreferences) {
    constructor(context: Context) : this(context.getSharedPreferences("settings", Context.MODE_PRIVATE))

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    fun update(change: (Settings) -> Settings) {
        val next = change(_settings.value)
        _settings.value = next
        save(next)
    }

    private fun load(): Settings {
        val d = Settings()
        return Settings(
            fuel = prefs.getString("fuel", null)?.let { n -> FuelType.entries.firstOrNull { it.name == n } } ?: d.fuel,
            sort = prefs.getString("sort", null)?.let { n -> SortMode.entries.firstOrNull { it.name == n } } ?: d.sort,
            radiusKm = prefs.getInt("radiusKm", d.radiusKm),
            brands = prefs.getStringSet("brands", null) ?: d.brands,
            consumptionLPer100Km = prefs.getFloat("consumption", d.consumptionLPer100Km.toFloat()).toDouble(),
            fillLitres = prefs.getFloat("fillLitres", d.fillLitres.toFloat()).toDouble(),
            maxAgeDays = prefs.getInt("maxAgeDays", d.maxAgeDays),
            discountMilliByBrand = DiscountCodec.decode(prefs.getStringSet("discounts", null) ?: emptySet()),
            manualPlace = prefs.getString("manualPlace", null),
        )
    }

    private fun save(s: Settings) {
        prefs.edit()
            .putString("fuel", s.fuel.name)
            .putString("sort", s.sort.name)
            .putInt("radiusKm", s.radiusKm)
            .putStringSet("brands", s.brands)
            .putFloat("consumption", s.consumptionLPer100Km.toFloat())
            .putFloat("fillLitres", s.fillLitres.toFloat())
            .putInt("maxAgeDays", s.maxAgeDays)
            .putStringSet("discounts", DiscountCodec.encode(s.discountMilliByBrand))
            .putString("manualPlace", s.manualPlace)
            .apply()
    }
}
