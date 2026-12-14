package pt.mcampilho.atestar.data.repo

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import pt.mcampilho.atestar.domain.FuelPrice
import pt.mcampilho.atestar.domain.FuelType
import pt.mcampilho.atestar.domain.Snapshot
import pt.mcampilho.atestar.domain.Station
import pt.mcampilho.atestar.domain.StationDetail
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

private class FakeStore : LocalStore {
    val data = MutableStateFlow(Snapshot(emptyList(), emptyList()))
    var last: Long? = null
    var date: LocalDateTime? = null
    override fun snapshot(): Flow<Snapshot> = data
    override suspend fun replace(snapshot: Snapshot, refreshedAtMillis: Long) {
        data.value = snapshot; last = refreshedAtMillis; date = snapshot.prices.maxOfOrNull { it.updatedAt }
    }
    override suspend fun lastRefreshMillis() = last
    override suspend fun dataDate() = date
    val details = mutableMapOf<Int, Pair<StationDetail, Long>>()
    override suspend fun detail(stationId: Int) = details[stationId]
    override suspend fun putDetail(stationId: Int, detail: StationDetail, fetchedAtMillis: Long) {
        details[stationId] = detail to fetchedAtMillis
    }
}

class FuelRepositoryTest {
    private val hour = FuelRepository.AUTO_INTERVAL_MS
    private var now = 1_000_000_000L
    private val store = FakeStore()
    private var fetches = 0
    private var next: () -> Snapshot = { snap(1700) }

    private fun snap(milli: Int) = Snapshot(
        listOf(Station(1, "S", "B", "T", "D", "M", "L", "A", "P", 38.7, -9.1)),
        listOf(FuelPrice(1, FuelType.DIESEL, milli, LocalDateTime.of(2026, 12, 8, 10, 25))),
    )

    private fun repo() = FuelRepository({ fetches++; next() }, store) { now }

    @Test fun firstRefreshFillsCacheAndRecordsDate() = runTest {
        val r = repo()
        assertEquals(RefreshOutcome.REFRESHED, r.refreshIfStale())
        assertEquals(1700, r.snapshot.first().prices.single().priceMilli)
        assertEquals(now, r.lastRefreshMillis())
        assertEquals(LocalDateTime.of(2026, 12, 8, 10, 25), r.dataDate())
    }

    @Test fun autoRefreshAtMostOncePerHour() = runTest {
        val r = repo()
        r.refreshIfStale()
        now += hour - 1
        assertEquals(RefreshOutcome.SKIPPED_FRESH, r.refreshIfStale())
        now += 1
        assertEquals(RefreshOutcome.REFRESHED, r.refreshIfStale())
        assertEquals(2, fetches)
    }

    @Test fun manualRefreshOnlyDebouncedByOneMinute() = runTest {
        val r = repo()
        r.refreshNow()
        now += 30_000
        assertEquals(RefreshOutcome.SKIPPED_FRESH, r.refreshNow())
        now += 31_000
        assertEquals(RefreshOutcome.REFRESHED, r.refreshNow())
    }

    @Test fun failureKeepsOldCacheAndReportsError() = runTest {
        val r = repo()
        r.refreshIfStale()
        now += hour
        next = { error("network down") }
        assertEquals(RefreshOutcome.FAILED, r.refreshIfStale())
        assertEquals(1700, r.snapshot.first().prices.single().priceMilli)
        assertEquals(now - hour, r.lastRefreshMillis())      // not updated on failure
        assertIs<RefreshState.Failed>(r.state.value)
        next = { snap(1650) }
        assertEquals(RefreshOutcome.REFRESHED, r.refreshIfStale())  // retries right away after a failure
        assertEquals(RefreshState.Idle, r.state.value)
    }

    @Test fun emptyDownloadIsRejected() = runTest {
        val r = repo()
        r.refreshIfStale()
        now += hour
        next = { Snapshot(emptyList(), emptyList()) }
        assertEquals(RefreshOutcome.FAILED, r.refreshIfStale())
        assertEquals(1, r.snapshot.first().stations.size)
    }

    // --- detail cache -------------------------------------------------------------------------
    private var detailFetches = 0
    private var detailNext: () -> StationDetail = { StationDetail(weekdays = "07:00-23:00") }
    private fun detailRepo() = FuelRepository({ snap(1) }, store, { detailFetches++; detailNext() }) { now }

    @Test fun detailIsCachedForADay() = runTest {
        val r = detailRepo()
        assertEquals("07:00-23:00", r.detail(7)?.weekdays)
        now += FuelRepository.DETAIL_TTL_MS - 1
        r.detail(7)
        assertEquals(1, detailFetches)
        now += 1
        r.detail(7)
        assertEquals(2, detailFetches)
    }

    @Test fun detailFallsBackToStaleCacheOnFailure() = runTest {
        val r = detailRepo()
        r.detail(7)
        now += FuelRepository.DETAIL_TTL_MS
        detailNext = { error("offline") }
        assertEquals("07:00-23:00", r.detail(7)?.weekdays)
        assertEquals(null, r.detail(8))     // never fetched and offline
    }
}
