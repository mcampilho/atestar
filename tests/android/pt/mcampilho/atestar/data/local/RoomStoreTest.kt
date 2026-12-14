package pt.mcampilho.atestar.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import pt.mcampilho.atestar.data.repo.RoomLocalStore
import pt.mcampilho.atestar.domain.FuelPrice
import pt.mcampilho.atestar.domain.FuelType
import pt.mcampilho.atestar.domain.Snapshot
import pt.mcampilho.atestar.domain.Station
import pt.mcampilho.atestar.domain.StationDetail
import java.time.LocalDateTime
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Runs on a device/emulator: exercises the real Room DAO and SQLite through [RoomLocalStore]. */
@RunWith(AndroidJUnit4::class)
class RoomStoreTest {
    private lateinit var db: AtestarDatabase
    private lateinit var store: RoomLocalStore

    @Before fun open() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AtestarDatabase::class.java).allowMainThreadQueries().build()
        store = RoomLocalStore(db.fuelDao())
    }

    @After fun close() = db.close()

    private fun station(id: Int, brand: String = "GALP") =
        Station(id, "POSTO $id", brand, "Outro", "Lisboa", "Lisboa", "Lisboa", "Rua X", "1000-001", 38.7 + id / 100.0, -9.1)

    private fun price(id: Int, fuel: FuelType, milli: Int, at: LocalDateTime = LocalDateTime.of(2026, 12, 8, 10, 25)) =
        FuelPrice(id, fuel, milli, at)

    @Test fun replaceThenReadReturnsSameData() = runTest {
        val snap = Snapshot(
            listOf(station(1), station(2, "PRIO")),
            listOf(price(1, FuelType.DIESEL, 1699), price(1, FuelType.GASOLINE_95, 1799), price(2, FuelType.DIESEL, 1659)),
        )
        store.replace(snap, 1_000L)
        val read = store.snapshot().first()
        assertEquals(snap.stations.toSet(), read.stations.toSet())
        assertEquals(snap.prices.toSet(), read.prices.toSet())
    }

    @Test fun secondReplaceSwapsEverythingAtomically() = runTest {
        store.replace(Snapshot(listOf(station(1), station(2)), listOf(price(1, FuelType.DIESEL, 1699), price(2, FuelType.DIESEL, 1659))), 1_000L)
        store.replace(Snapshot(listOf(station(3)), listOf(price(3, FuelType.LPG, 899))), 2_000L)
        val read = store.snapshot().first()
        assertEquals(listOf(3), read.stations.map { it.id })
        assertEquals(listOf(FuelType.LPG), read.prices.map { it.fuel })
    }

    @Test fun metaKeepsLastRefreshAndNewestDataDate() = runTest {
        assertNull(store.lastRefreshMillis())
        assertNull(store.dataDate())
        store.replace(
            Snapshot(
                listOf(station(1)),
                listOf(
                    price(1, FuelType.DIESEL, 1699, LocalDateTime.of(2026, 12, 7, 8, 0)),
                    price(1, FuelType.LPG, 899, LocalDateTime.of(2026, 12, 9, 17, 30)),
                ),
            ),
            5_000L,
        )
        assertEquals(5_000L, store.lastRefreshMillis())
        assertEquals(LocalDateTime.of(2026, 12, 9, 17, 30), store.dataDate())
    }

    @Test fun priceWithUnknownFuelIdIsIgnoredOnRead() = runTest {
        store.replace(Snapshot(listOf(station(1)), listOf(price(1, FuelType.DIESEL, 1699))), 1_000L)
        db.fuelDao().insertPrices(listOf(PriceEntity(1, fuelId = 9999, priceMilli = 1234, updatedAt = "2026-12-08T10:25")))
        assertEquals(listOf(FuelType.DIESEL), store.snapshot().first().prices.map { it.fuel })
    }

    @Test fun stationDetailRoundTripsAndOverwrites() = runTest {
        assertNull(store.detail(7))
        val d = StationDetail("07:00-23:00", "08:00-20:00", "Fechado", "", listOf("Lavagem", "WC"), listOf("Multibanco"))
        store.putDetail(7, d, 10L)
        assertEquals(d to 10L, store.detail(7))
        store.putDetail(7, d.copy(weekdays = "Aberto 24 horas"), 20L)
        assertEquals("Aberto 24 horas", store.detail(7)?.first?.weekdays)
        assertEquals(20L, store.detail(7)?.second)
    }
}
