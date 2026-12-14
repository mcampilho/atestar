package pt.mcampilho.atestar.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import pt.mcampilho.atestar.AppContainer
import pt.mcampilho.atestar.data.location.Fix
import pt.mcampilho.atestar.data.prefs.Settings
import pt.mcampilho.atestar.data.repo.RefreshState
import pt.mcampilho.atestar.domain.FuelPrice
import pt.mcampilho.atestar.domain.Location
import pt.mcampilho.atestar.domain.RankedStation
import pt.mcampilho.atestar.domain.RankingCalculator
import pt.mcampilho.atestar.domain.RankingQuery
import pt.mcampilho.atestar.domain.Snapshot
import pt.mcampilho.atestar.domain.Station
import pt.mcampilho.atestar.domain.StationDetail
import java.time.LocalDateTime

data class UiState(
    val settings: Settings = Settings(),
    val items: List<RankedStation> = emptyList(),
    val hasData: Boolean = false,
    /** Null when there is neither a GPS fix nor a chosen place. */
    val origin: Location? = null,
    val refresh: RefreshState = RefreshState.Idle,
    val lastRefreshMillis: Long? = null,
    val dataDate: LocalDateTime? = null,
    val brands: List<String> = emptyList(),
    val municipalities: List<String> = emptyList(),
    val now: LocalDateTime = LocalDateTime.now(),
)

data class DetailUi(
    val station: Station,
    val prices: List<FuelPrice>,
    val detail: StationDetail? = null,
    val loading: Boolean = true,
)

class MainViewModel(private val c: AppContainer) : ViewModel() {
    @Volatile private var latest = Snapshot(emptyList(), emptyList())
    private val _detail = MutableStateFlow<DetailUi?>(null)
    val detail: StateFlow<DetailUi?> = _detail

    private val gps = MutableStateFlow<Location?>(null)
    private val meta = MutableStateFlow<Pair<Long?, LocalDateTime?>>(null to null)

    val settings: StateFlow<Settings> = c.settings.settings

    val state: StateFlow<UiState> = combine(
        c.repository.snapshot, c.settings.settings, gps, c.repository.state, meta,
    ) { snapshot, s, gpsFix, refresh, (last, dataDate) ->
        latest = snapshot
        val origin = s.manualPlace?.let { placeCentre(snapshot, it) } ?: gpsFix
        val now = LocalDateTime.now()
        val items = if (origin == null) emptyList() else RankingCalculator.rank(
            snapshot,
            RankingQuery(
                fuel = s.fuel, origin = origin, sort = s.sort, car = s.car,
                radiusKm = s.radiusKm.toDouble(), brands = s.brands,
                discountMilliByBrand = s.discountMilliByBrand, maxAgeDays = s.maxAgeDays.toLong(), now = now,
            ),
        ).take(MAX_ITEMS)
        UiState(
            settings = s, items = items, hasData = snapshot.stations.isNotEmpty(), origin = origin,
            refresh = refresh, lastRefreshMillis = last, dataDate = dataDate,
            brands = snapshot.stations.map { it.brand }.filter { it.isNotBlank() }.distinct().sorted(),
            municipalities = snapshot.stations.map { it.municipality }.filter { it.isNotBlank() }.distinct().sorted(),
            now = now,
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    init {
        viewModelScope.launch {
            loadMeta()
            c.repository.refreshIfStale()
            loadMeta()
        }
        refreshLocation()
    }

    fun refreshNow() {
        viewModelScope.launch {
            c.repository.refreshNow()
            loadMeta()
        }
    }

    fun refreshLocation() {
        viewModelScope.launch {
            // Show the last known position at once, then replace it with a fresh precise one when there is one.
            c.location.current()?.let { gps.value = it }
            c.location.locateNow()?.takeIf { it.isPrecise }?.let { gps.value = it.location }
        }
    }

    /** Fresh position for the "centre on me" button (null if none). A precise one also becomes the ranking origin. */
    suspend fun locateMe(): Fix? = c.location.locateNow()?.also { if (it.isPrecise) gps.value = it.location }

    fun openDetail(stationId: Int) {
        val station = latest.stations.firstOrNull { it.id == stationId } ?: return
        val prices = latest.prices.filter { it.stationId == stationId }.sortedBy { it.fuel.ordinal }
        _detail.value = DetailUi(station, prices)
        viewModelScope.launch {
            val d = c.repository.detail(stationId)
            _detail.value = _detail.value?.takeIf { it.station.id == stationId }?.copy(detail = d, loading = false)
        }
    }

    fun closeDetail() {
        _detail.value = null
    }

    fun hasLocationPermission() = c.location.hasPermission()

    fun update(change: (Settings) -> Settings) = c.settings.update(change)

    private suspend fun loadMeta() {
        meta.value = c.repository.lastRefreshMillis() to c.repository.dataDate()
    }

    private fun placeCentre(snapshot: Snapshot, municipality: String): Location? {
        val sts = snapshot.stations.filter { it.municipality == municipality }
        if (sts.isEmpty()) return null
        return Location(sts.map { it.lat }.average(), sts.map { it.lon }.average())
    }

    private companion object {
        const val MAX_ITEMS = 200
    }
}

