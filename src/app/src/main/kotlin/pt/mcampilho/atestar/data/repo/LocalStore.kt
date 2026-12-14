package pt.mcampilho.atestar.data.repo

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import pt.mcampilho.atestar.data.local.FuelDao
import pt.mcampilho.atestar.data.local.StationDetailEntity
import pt.mcampilho.atestar.data.local.MetaEntity
import pt.mcampilho.atestar.data.local.toDomain
import pt.mcampilho.atestar.data.local.toEntity
import pt.mcampilho.atestar.domain.Snapshot
import pt.mcampilho.atestar.domain.StationDetail
import java.time.LocalDateTime

/** Persistence used by [FuelRepository]; Room in the app, an in-memory fake in tests. */
interface LocalStore {
    fun snapshot(): Flow<Snapshot>

    /** Replaces everything atomically and records when it happened (epoch millis). */
    suspend fun replace(snapshot: Snapshot, refreshedAtMillis: Long)

    suspend fun lastRefreshMillis(): Long?

    suspend fun detail(stationId: Int): Pair<StationDetail, Long>?

    suspend fun putDetail(stationId: Int, detail: StationDetail, fetchedAtMillis: Long)

    /** Most recent price date seen in the stored data (DGEG data date). */
    suspend fun dataDate(): LocalDateTime?
}

class RoomLocalStore(private val dao: FuelDao) : LocalStore {
    override fun snapshot(): Flow<Snapshot> =
        combine(dao.stations(), dao.prices()) { stations, prices ->
            Snapshot(stations.map { it.toDomain() }, prices.mapNotNull { it.toDomain() })
        }.distinctUntilChanged()

    override suspend fun replace(snapshot: Snapshot, refreshedAtMillis: Long) {
        val dataDate = snapshot.prices.maxOfOrNull { it.updatedAt }
        val meta = buildList {
            add(MetaEntity(KEY_LAST_REFRESH, refreshedAtMillis.toString()))
            if (dataDate != null) add(MetaEntity(KEY_DATA_DATE, dataDate.toString()))
        }
        dao.replaceAll(snapshot.stations.map { it.toEntity() }, snapshot.prices.map { it.toEntity() }, meta)
    }

    override suspend fun lastRefreshMillis(): Long? = dao.meta(KEY_LAST_REFRESH)?.toLongOrNull()

    override suspend fun detail(stationId: Int): Pair<StationDetail, Long>? {
        val e = dao.detail(stationId) ?: return null
        val d = runCatching { json.decodeFromString<StationDetail>(e.json) }.getOrNull() ?: return null
        return d to e.fetchedAt
    }

    override suspend fun putDetail(stationId: Int, detail: StationDetail, fetchedAtMillis: Long) =
        dao.putDetail(StationDetailEntity(stationId, json.encodeToString(detail), fetchedAtMillis))

    override suspend fun dataDate(): LocalDateTime? =
        dao.meta(KEY_DATA_DATE)?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }

    private val json = Json { ignoreUnknownKeys = true }

    private companion object {
        const val KEY_LAST_REFRESH = "lastSuccessfulRefresh"
        const val KEY_DATA_DATE = "dataDate"
    }
}

