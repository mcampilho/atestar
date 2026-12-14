package pt.mcampilho.atestar.data.repo

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import pt.mcampilho.atestar.data.remote.DgegApi
import pt.mcampilho.atestar.domain.Snapshot
import pt.mcampilho.atestar.domain.StationDetail
import java.time.LocalDateTime
import java.util.concurrent.CancellationException

/** Where fresh data comes from (the DGEG API in the app, a fake in tests). */
fun interface SnapshotSource {
    suspend fun fetch(): Snapshot
}

class DgegSnapshotSource(
    private val api: DgegApi,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : SnapshotSource {
    override suspend fun fetch(): Snapshot = withContext(dispatcher) { api.fetchSnapshot() }
}

/** Fetches the per-station extras (hours etc.). */
fun interface DetailSource {
    suspend fun fetch(stationId: Int): StationDetail
}

class DgegDetailSource(
    private val api: DgegApi,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : DetailSource {
    override suspend fun fetch(stationId: Int): StationDetail = withContext(dispatcher) { api.fetchDetail(stationId) }
}

sealed interface RefreshState {
    data object Idle : RefreshState
    data object Refreshing : RefreshState
    data class Failed(val message: String) : RefreshState
}

enum class RefreshOutcome { REFRESHED, SKIPPED_FRESH, SKIPPED_BUSY, FAILED }

/**
 * Single source of truth: the UI always reads the local cache; refreshes replace it atomically
 * and only when the download succeeded completely.
 */
class FuelRepository(
    private val source: SnapshotSource,
    private val store: LocalStore,
    private val detailSource: DetailSource = DetailSource { throw UnsupportedOperationException("no detail source") },
    private val clockMillis: () -> Long = System::currentTimeMillis,
) {
    private val mutex = Mutex()
    private val _state = MutableStateFlow<RefreshState>(RefreshState.Idle)
    val state: StateFlow<RefreshState> = _state.asStateFlow()

    val snapshot: Flow<Snapshot> = store.snapshot()

    suspend fun lastRefreshMillis(): Long? = store.lastRefreshMillis()
    suspend fun dataDate(): LocalDateTime? = store.dataDate()

    /**
     * Hours/services of one station: cached for [DETAIL_TTL_MS]; if the network fails, an older
     * cached copy is still returned; null only when there is nothing at all.
     */
    suspend fun detail(stationId: Int): StationDetail? {
        val cached = store.detail(stationId)
        if (cached != null && clockMillis() - cached.second < DETAIL_TTL_MS) return cached.first
        return try {
            detailSource.fetch(stationId).also { store.putDetail(stationId, it, clockMillis()) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            cached?.first
        }
    }

    /** Automatic refresh on app open: runs only if the cache is at least [AUTO_INTERVAL_MS] old. */
    suspend fun refreshIfStale(): RefreshOutcome = refresh(AUTO_INTERVAL_MS)

    /** User-triggered refresh: only debounced by [MANUAL_INTERVAL_MS]. */
    suspend fun refreshNow(): RefreshOutcome = refresh(MANUAL_INTERVAL_MS)

    private suspend fun refresh(minAgeMs: Long): RefreshOutcome {
        if (!mutex.tryLock()) return RefreshOutcome.SKIPPED_BUSY
        try {
            val last = store.lastRefreshMillis()
            if (last != null && clockMillis() - last < minAgeMs) return RefreshOutcome.SKIPPED_FRESH
            _state.value = RefreshState.Refreshing
            return try {
                val fresh = source.fetch()
                check(fresh.stations.isNotEmpty() && fresh.prices.isNotEmpty()) { "Empty data received" }
                store.replace(fresh, clockMillis())
                _state.value = RefreshState.Idle
                RefreshOutcome.REFRESHED
            } catch (e: CancellationException) {
                _state.value = RefreshState.Idle
                throw e
            } catch (e: Exception) {
                // Keep the old cache untouched; the UI shows it with its date.
                _state.value = RefreshState.Failed(e.message ?: e.javaClass.simpleName)
                RefreshOutcome.FAILED
            }
        } finally {
            mutex.unlock()
        }
    }

    companion object {
        const val AUTO_INTERVAL_MS = 60L * 60 * 1000
        const val MANUAL_INTERVAL_MS = 60L * 1000
        const val DETAIL_TTL_MS = 24L * 60 * 60 * 1000
    }
}

